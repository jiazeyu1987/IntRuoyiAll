package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionSignatureDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionSignatureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO;
import com.alibaba.fastjson.JSON;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
// Verification DTOs are consumer-port fixtures, not evidence of the creation-audit algorithm.
class MesSubmissionSignatureIdentityReaderTest {
    @Mock ElectronicSignatureQueryService signatures;
    @Mock MesProProcessPoolEventMapper events;
    @Mock MesProBatchRecordExecutionSignatureMapper simulations;
    @Mock MesProductionSubmissionReadBinding productionBinding;
    @InjectMocks MesSubmissionSignatureIdentityReader reader;
    private final LocalDateTime signedAt = LocalDateTime.of(2026,10,4,10,0);
    @BeforeEach void tenant() {
        cn.iocoder.yudao.module.mes.service.pro.MesVerifiedConsumerFixture.wire(reader, signatures, 1L);
        TenantContextHolder.setTenantId(1L);
        lenient().when(productionBinding.require(any(), any())).thenReturn(
                new MesProductionSubmitSignatureContext(100L,40L,30L,"submission"));
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void internalSignatureIsReadableOnlyOnItsOriginalOrderWithoutAnAllocation() {
        var orders = mock(MesProcessPoolActiveOrderMapper.class);
        var snapshots = mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
        var allocations = mock(MesProcessPoolReportAllocationMapper.class);
        var binding = new MesProductionSubmissionReadBinding(orders, snapshots, allocations);
        var internalReader = new MesSubmissionSignatureIdentityReader(signatures, events, simulations, binding);
        cn.iocoder.yudao.module.mes.service.pro.MesVerifiedConsumerFixture.wire(internalReader, signatures, 1L);
        for (long orderId : new long[]{100L, 101L}) {
            var order = MesProcessPoolActiveOrderDO.builder().id(orderId).workOrderId(20L).routeId(50L).build();
            order.setTenantId(1L);
            when(orders.selectByIdIgnoreDeleted(orderId)).thenReturn(order);
        }
        var snapshot = MesProcessPoolActiveOrderProcessSnapshotDO.builder().activeOrderId(100L)
                .workOrderId(20L).routeId(50L).routeProcessId(40L).processId(30L).build();
        snapshot.setTenantId(1L);
        when(snapshots.selectByActiveOrderAndProcess(100L, 40L, 30L)).thenReturn(snapshot);
        var event = event("PRODUCTION_SUBMIT").setEventType(MesProProcessPoolEventDO.EVENT_TYPE_INTERNAL_SUBMIT)
                .setWorkOrderId(20L).setRouteId(50L).setFeedbackSourceType("MES_PRO_FEEDBACK")
                .setRawPayload("""
                        {"signatureIdentityDomain":"MES_EMPLOYEE_PROFILE","activeOrderId":100,
                         "internalProcess":{"sequence":1,"name":"压活塞","count":4}}
                        """);
        when(signatures.getById(70L)).thenReturn(evidence("PRODUCTION_SUBMIT", "MES_EMPLOYEE_PROFILE", 1L, 7L, 99L, "Frozen B"));
        valid();

        var signature = internalReader.readInternalSource(event, 100L);
        assertEquals("Frozen B", signature.getSignerName());
        assertEquals(70L, signature.getSignatureId());
        assertThrows(IllegalStateException.class, () -> internalReader.readInternalSource(event, 101L));
        assertThrows(IllegalStateException.class, () -> binding.require(event, 100L));
        verifyNoInteractions(allocations);
    }

    @Test void allocatedTargetDoesNotReplaceOriginalSignedOrder() {
        var event = event("PRODUCTION_SUBMIT").setRawPayload(
                "{\"activeOrderId\":100,\"signatureIdentityDomain\":\"MES_EMPLOYEE_PROFILE\"}");
        when(events.selectById(11L)).thenReturn(event);
        when(signatures.getById(70L)).thenReturn(evidence("PRODUCTION_SUBMIT", "MES_EMPLOYEE_PROFILE", 1L, 7L, 99L, "Frozen B"));
        valid();
        assertEquals("Frozen B", reader.read(70L, 11L, 101L, "PRODUCTION_SUBMIT").getSignerName());
    }

    @Test void selectedTemporarySignerBUsesFrozenNameInsteadOfOperatorAOrSameIdSystemUser() {
        var event = event("PRODUCTION_SUBMIT");
        when(events.selectById(11L)).thenReturn(event);
        when(signatures.getById(70L)).thenReturn(evidence("PRODUCTION_SUBMIT", "MES_EMPLOYEE_PROFILE", 1L, 7L, 99L, "Frozen B"));
        valid();
        var result = reader.read(70L,11L,100L,"PRODUCTION_SUBMIT");
        assertEquals("Frozen B",result.getSignerName()); assertEquals(signedAt,result.getSignedAt());
        assertEquals(70L,result.getSignatureId());
    }
    @Test void selectedSystemPqcEmployeeIsIndependentOfOperatorAndSameIdProfile() {
        when(events.selectById(11L)).thenReturn(event("PQC_SUBMIT"));
        when(signatures.getById(70L)).thenReturn(evidence("PQC_SUBMIT", "SYSTEM_USER",1L,7L,99L,"Frozen PQC B"));
        valid();
        var signature = reader.read(70L,11L,100L,"PQC_SUBMIT");
        assertEquals("Frozen PQC B", signature.getSignerName());
        var submission = new MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail()
                .setBusinessDate(signedAt.minusDays(2).toLocalDate()).setSubmitterSignatures(List.of(signature));
        assertEquals(signedAt.toLocalDate(), submission.getInspectionDate());
    }

    @Test void selectedInspectionDateSurvivesProjectionWithoutChangingProductionOrSigningTime() throws Exception {
        var completedAt = signedAt.minusDays(1).withHour(23).withMinute(59);
        var productionDate = signedAt.minusDays(2).toLocalDate();
        var row = spy(evidence("PQC_SUBMIT", "SYSTEM_USER", 1L, 7L, 99L, "Frozen PQC B"));
        doReturn(completedAt).when(row).businessOccurredAt();
        when(events.selectById(11L)).thenReturn(event("PQC_SUBMIT"));
        when(signatures.getById(70L)).thenReturn(row);
        valid();
        var submission = new MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail()
                .setBusinessDate(productionDate)
                .setSubmitterSignatures(List.of(reader.read(70L, 11L, 100L, "PQC_SUBMIT")))
                .setReviewerSignatures(List.of(new MesTeamLeaderActiveOrderDetail.SignatureDetail()
                        .setSignedAt(signedAt.plusDays(1))));
        var detail = new MesTeamLeaderActiveOrderDetail().setPqcSubmissions(List.of(submission));
        var response = cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team
                .MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(detail).getPqcSubmissions().get(0);
        assertEquals(signedAt, response.getSubmitterSignatures().get(0).getSignedAt());
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
                .enable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        var json = mapper.readTree(mapper.writeValueAsString(response));
        assertEquals("2026-10-03", json.get("inspectionDate").asText());
        assertEquals("2026-10-02", json.get("businessDate").asText());
    }

    @Test void taskDateAloneCannotEstablishInspectionDate() {
        var submission = new MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail()
                .setBusinessDate(signedAt.toLocalDate());
        assertNull(submission.getInspectionDate());
    }
    @Test void wrongTenantDomainSignerAndOperatorRemainRejected() {
        valid();
        when(events.selectById(11L)).thenReturn(event("PRODUCTION_SUBMIT"));
        for (var evidence : java.util.List.of(
                evidence("PRODUCTION_SUBMIT","SYSTEM_USER",1L,7L,99L,"B"),
                evidence("PRODUCTION_SUBMIT","MES_EMPLOYEE_PROFILE",2L,7L,99L,"B"),
                evidence("PRODUCTION_SUBMIT","MES_EMPLOYEE_PROFILE",1L,8L,99L,"B"),
                evidence("PRODUCTION_SUBMIT","MES_EMPLOYEE_PROFILE",1L,7L,98L,"B"))) {
            when(signatures.getById(70L)).thenReturn(evidence);
            assertThrows(IllegalStateException.class,()->reader.read(70L,11L,100L,"PRODUCTION_SUBMIT"));
        }
        verify(signatures,times(4)).verifyEvidence(70L);
    }
    @Test void formalMissingIdentityCannotBeReinterpretedAsSimulation() {
        when(events.selectById(11L)).thenReturn(event("PRODUCTION_SUBMIT"));
        var evidence = evidence("PRODUCTION_SUBMIT","MES_EMPLOYEE_PROFILE",1L,7L,99L,"B");
        var json=JSON.parseObject(evidence.canonicalContentJson()); json.remove("signatureIdentity");
        when(signatures.getById(70L)).thenReturn(withContent(evidence,json.toJSONString()));
        assertThrows(IllegalStateException.class,()->reader.read(70L,11L,100L,"PRODUCTION_SUBMIT"));
        verifyNoInteractions(simulations);
    }
    @Test void wrongAssociationAndHashMismatchCannotProduceSignerDisplay() {
        var event=event("PRODUCTION_SUBMIT"); when(events.selectById(11L)).thenReturn(event);
        event.setSignatureId(71L);
        assertThrows(IllegalStateException.class,()->reader.read(70L,11L,100L,"PRODUCTION_SUBMIT"));
        verifyNoInteractions(signatures);
        event.setSignatureId(70L);
        when(signatures.getById(70L)).thenReturn(evidence("PRODUCTION_SUBMIT","MES_EMPLOYEE_PROFILE",1L,7L,99L,"B"));
        when(signatures.verifyEvidence(70L)).thenReturn(new ElectronicSignatureVerificationDTO(70L,"MISMATCH","c","changed","e","e","SHA-256","v1",
                "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "MISMATCH", "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND",
                "CONSISTENT", List.of("DIGEST_MISMATCH"), LocalDateTime.of(2026, 10, 7, 12, 0), "V1"));
        assertThrows(IllegalStateException.class,()->reader.read(70L,11L,100L,"PRODUCTION_SUBMIT"));
    }
    @Test void explicitStage1ProductionAndPqcSessionRecordsRemainNonFormalDisplay() {
        for (String action : java.util.List.of("PRODUCTION_SUBMIT","PQC_SUBMIT")) {
            var event=event(action).setTemplateType("PRODUCTION_SUBMIT".equals(action)?"SIMULATED_PRODUCTION_SUBMIT":"SIMULATED_PQC_INSPECTION")
                    .setRawPayload("{\"simulated\":true,\"simulationStage\":\"STAGE1\"}")
                    .setSignatureSnapshot("{\"simulated\":true,\"signatureId\":70,\"actorId\":7,\"objectId\":100,\"actionType\":\""+action+"\"}");
            when(events.selectById(11L)).thenReturn(event);
            var projection=MesProBatchRecordExecutionSignatureDO.builder().id(70L).actorId(7L).actionType(action)
                    .signatureMode("SIMULATION_SESSION").passwordVerified(false).reviewSourceType("MES_ACTIVE_ORDER_SIMULATION")
                    .reviewSourceId(100L).signedAt(signedAt).actorName("Simulation B").build();
            when(simulations.selectSimulationActivity(70L)).thenReturn(projection);
            var result=reader.read(70L,11L,100L,action);
            assertEquals("Simulation B（模拟）",result.getSignerName());
            assertEquals("SIMULATION_SESSION",result.getRole()); assertNull(result.getSignatureId());
            projection.setPasswordVerified(true);
            assertThrows(IllegalStateException.class,()->reader.read(70L,11L,100L,action));
        }
        verifyNoInteractions(signatures);
        verify(simulations, times(4)).selectSimulationActivity(70L);
        verify(simulations, never()).selectById(70L);
    }

    private MesProProcessPoolEventDO event(String action) {
        var event = new MesProProcessPoolEventDO().setId(11L).setEventType("PRODUCTION_SUBMIT".equals(action)?"PRODUCTION_SUBMIT":"PQC_INSPECTION")
                .setActualEmployeeId(7L).setSignatureUserId(7L).setDeviceAccountId(99L).setSignatureId(70L)
                .setRouteProcessId(40L).setProcessId(30L).setEventIdempotencyKey("submission")
                .setRawPayload("{\"signatureIdentityDomain\":\"MES_EMPLOYEE_PROFILE\"}")
                .setFeedbackSourceType("MES_PQC_INSPECTION_TASK").setFeedbackSourceId(200L);
        event.setTenantId(1L);return event;
    }
    private void valid() { when(signatures.verifyEvidence(70L)).thenReturn(new ElectronicSignatureVerificationDTO(70L,"VALID","c","c","e","e","SHA-256","v1",
            "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "CONSISTENT", "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND",
            "CONSISTENT", List.of(), LocalDateTime.of(2026, 10, 7, 12, 0), "V1")); }
    private ElectronicSignatureEvidenceDTO evidence(String action,String domain,Long tenant,Long signer,Long operator,String name) {
        boolean production="PRODUCTION_SUBMIT".equals(action);
        String sourceType=production?MesProductionSubmitSignatureContext.SOURCE_TYPE:"MES_PQC_INSPECTION_TASK";
        Long sourceId=production?100L:200L;
        String sourceName=production?new MesProductionSubmitSignatureContext(100L,40L,30L,"submission").sourceName():"PQC task";
        String subject=MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L,action,null,null,null,null,null,null,null,sourceType,sourceId,sourceName,null,null,null,null,null);
        var json=JSON.parseObject(MesBatchRecordSignatureSubjectAdapter.canonicalBusinessContent(subject,action,"reason"));
        json.put("reviewSourceName",sourceName);
        json.put("signatureIdentity",Map.of("domain",domain,"tenantId",tenant,"signerId",signer,"operatorId",operator,"displayName",name));
        return new ElectronicSignatureEvidenceDTO(70L,"MES",action,"MES_BATCH_RECORD",subject,MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject),7L,action,action,"reason",signedAt,"time",("MES_EMPLOYEE_PROFILE".equals(domain)?"SESSION_PLUS_EMPLOYEE_PROFILE_PASSWORD":"SESSION_PLUS_SELECTED_USER_PASSWORD"),"c","e","SHA-256","v1","p1","VALID",null,null,null,null,json.toJSONString(),null,null,null,"Current different name");
    }
    private ElectronicSignatureEvidenceDTO withContent(ElectronicSignatureEvidenceDTO e,String json) {
        return new ElectronicSignatureEvidenceDTO(e.id(),e.moduleCode(),e.actionCode(),e.subjectType(),e.subjectId(),e.subjectVersion(),e.actorId(),e.meaningCode(),e.meaningLabel(),e.reason(),e.signedAt(),e.timeEvidenceId(),e.authenticationMethod(),e.contentHash(),e.evidenceHash(),e.algorithm(),e.keyVersion(),e.policyVersion(),e.verificationStatus(),e.processInstanceId(),e.taskId(),e.nodeCode(),e.nodeOrder(),json,e.beforeContentJson(),e.afterContentJson(),e.fieldDiffJson(),e.actorDisplayName());
    }
}
