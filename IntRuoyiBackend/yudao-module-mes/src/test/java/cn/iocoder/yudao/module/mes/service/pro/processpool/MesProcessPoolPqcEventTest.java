package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesPqcProcessSignatureContext;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreatePqcInspectionReqDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionReportManagementSummaryService;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_PQC_RESULT_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Import(MesProcessPoolEventServiceImpl.class)
class MesProcessPoolPqcEventTest extends BaseDbUnitTest {

    @Resource
    private MesProcessPoolEventService processPoolEventService;

    @Resource
    private MesProProcessPoolEventMapper processPoolEventMapper;
    @Resource
    private MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    @MockitoBean
    private MesProductionReportManagementSummaryService reportManagementSummaryService;
    @MockitoBean
    private MesProEdhrNonconformanceReviewService nonconformanceReviewService;

    @Test
    void shouldStorePqcInspectionAsPoolEvent() {
        MesProcessPoolCreatePqcInspectionReqDTO req = validPqcReq();

        Long eventId = processPoolEventService.createPqcInspectionEvent(req);

        MesProProcessPoolEventDO event = processPoolEventMapper.selectById(eventId);
        assertEquals("PQC_INSPECTION", event.getEventType());
        assertEquals(req.getPqcSubmissionIdempotencyKey(), event.getEventIdempotencyKey());
        assertEquals(req.getTemplateType(), event.getTemplateType());
        assertEquals(req.getActualEmployeeId(), event.getSignatureUserId());
        assertNotNull(event.getServerSubmitTime());

        MesProProcessPoolPqcRecordDO pqcRecord = pqcRecordMapper.selectByEventId(eventId);
        assertNotNull(pqcRecord);
        assertEquals(event.getId(), pqcRecord.getEventId());
        assertEquals(event.getPoolId(), pqcRecord.getPoolId());
        assertEquals(req.getProductionSubmitEventId(), pqcRecord.getProductionSubmitEventId());
        assertEquals(req.getWorkOrderId(), pqcRecord.getWorkOrderId());
        assertEquals(req.getRouteId(), pqcRecord.getRouteId());
        assertNull(pqcRecord.getRouteProcessId());
        assertNull(pqcRecord.getProcessId());
        assertEquals(req.getQaProcessId(), pqcRecord.getQaProcessId());
        assertEquals(req.getInspectionResult(), pqcRecord.getInspectionResult());
        assertEquals(req.getActualEmployeeId(), pqcRecord.getActualEmployeeId());
        assertEquals(req.getSignatureId(), pqcRecord.getSignatureId());
        assertEquals(event.getServerSubmitTime(), pqcRecord.getServerSubmitTime());
        assertEquals(req.getRawPayload(), pqcRecord.getRawPayload());
        assertEquals(MesProProcessPoolPqcRecordDO.PROCESS_INSPECTION_AGGREGATION_STATUS_PENDING,
                pqcRecord.getProcessInspectionAggregationStatus());
    }

    @Test
    void shouldStorePqcInspectionFromTaskSourceWithoutProductionDeviceContext() {
        MesProcessPoolCreatePqcInspectionReqDTO req = validPqcReq();
        req.setDeviceAccountId(null);
        req.setDeviceId(null);
        req.setWorkstationId(null);
        req.setFeedbackSourceType("MES_PQC_INSPECTION_TASK");
        req.setFeedbackSourceId(7001L);
        req.setRecordbookSourceType("MES_PQC_INSPECTION_TASK");
        req.setRecordbookSourceId(7001L);

        Long eventId = processPoolEventService.createPqcInspectionEvent(req);

        MesProProcessPoolEventDO event = processPoolEventMapper.selectById(eventId);
        assertEquals("PQC_INSPECTION", event.getEventType());
        assertNull(event.getDeviceAccountId());
        assertNull(event.getDeviceId());
        assertNull(event.getWorkstationId());
        assertEquals("MES_PQC_INSPECTION_TASK", event.getFeedbackSourceType());
        assertEquals(7001L, event.getFeedbackSourceId());
        assertEquals("MES_PQC_INSPECTION_TASK", event.getRecordbookSourceType());
        assertEquals(7001L, event.getRecordbookSourceId());
        assertNotNull(pqcRecordMapper.selectByEventId(eventId));

        Long duplicateEventId = processPoolEventService.createPqcInspectionEvent(req);
        assertEquals(eventId, duplicateEventId);
        assertEquals(1L, processPoolEventMapper.selectCount());
        assertEquals(1L, pqcRecordMapper.selectCount());
    }

    @Test
    void taskSourceStoresOperatorWithoutInventingProductionDeviceContext() {
        var req = validPqcReq();
        req.setDeviceAccountId(7101L);
        req.setDeviceId(null);
        req.setWorkstationId(null);
        req.setFeedbackSourceType("MES_PQC_INSPECTION_TASK");
        req.setRecordbookSourceType("MES_PQC_INSPECTION_TASK");
        var eventId = processPoolEventService.createPqcInspectionEvent(req);
        var event = processPoolEventMapper.selectById(eventId);
        assertEquals(7101L, event.getDeviceAccountId());
        assertNull(event.getDeviceId());
        assertNull(event.getWorkstationId());
        assertEquals(eventId, processPoolEventService.findExistingPqcInspectionEventId(req).orElseThrow());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"deviceId", "workstationId", "operator"})
    void rejectsIncompletePhysicalDeviceContextAndInvalidOperator(String missing) {
        var req = validPqcReq();
        switch (missing) {
            case "deviceId" -> req.setDeviceId(null);
            case "workstationId" -> req.setWorkstationId(null);
            case "operator" -> { req.setDeviceAccountId(0L); req.setDeviceId(null); req.setWorkstationId(null); }
            default -> throw new AssertionError(missing);
        }
        assertThrows(ServiceException.class, () -> processPoolEventService.createPqcInspectionEvent(req));
        assertEquals(0L, processPoolEventMapper.selectCount());
        assertEquals(0L, pqcRecordMapper.selectCount());
    }

    @Test
    void shouldStorePqcInspectionFromTaskSourceWithoutProductionSubmitEvent() {
        MesProcessPoolCreatePqcInspectionReqDTO req = validPqcReq();
        req.setProductionSubmitEventId(null);
        req.setFeedbackSourceType("MES_PQC_INSPECTION_TASK");
        req.setFeedbackSourceId(7001L);
        req.setRecordbookSourceType("MES_PQC_INSPECTION_TASK");
        req.setRecordbookSourceId(7001L);

        Long eventId = processPoolEventService.createPqcInspectionEvent(req);

        MesProProcessPoolPqcRecordDO pqcRecord = pqcRecordMapper.selectByEventId(eventId);
        assertNotNull(pqcRecord);
        assertNull(pqcRecord.getProductionSubmitEventId());
    }

    @Test
    void shouldReturnSamePqcInspectionEventForDuplicateIdempotencyKey() {
        MesProcessPoolCreatePqcInspectionReqDTO req = validPqcReq();

        Long firstEventId = processPoolEventService.createPqcInspectionEvent(req);
        Long duplicateEventId = processPoolEventService.createPqcInspectionEvent(req);

        assertEquals(firstEventId, duplicateEventId);
        assertEquals(1L, processPoolEventMapper.selectCount());
        assertEquals(1L, pqcRecordMapper.selectCount());
        assertEquals(firstEventId,
                processPoolEventService.findExistingPqcInspectionEventId(req).orElseThrow());
    }

    @Test
    void shouldRejectUnsupportedPqcInspectionResult() {
        MesProcessPoolCreatePqcInspectionReqDTO req = validPqcReq();
        req.setInspectionResult("RECHECK");

        ServiceException ex = assertThrows(ServiceException.class,
                () -> processPoolEventService.createPqcInspectionEvent(req));

        assertEquals(PRO_PROCESS_POOL_PQC_RESULT_INVALID.getCode(), ex.getCode());
        assertEquals(0L, processPoolEventMapper.selectCount());
        assertEquals(0L, pqcRecordMapper.selectCount());
    }

    @Test
    void processSignatureCoversTwoTasksAtOneTimeAndRejectsUnlistedTask() {
        var req = validPqcReq();
        req.setFeedbackSourceType("MES_PQC_INSPECTION_TASK");
        req.setRecordbookSourceType("MES_PQC_INSPECTION_TASK");
        var scope = new MesPqcProcessSignatureContext(1L, 2L, req.getQaProcessId(), java.util.List.of(
                new MesPqcProcessSignatureContext.Member(7001L, "a".repeat(64)),
                new MesPqcProcessSignatureContext.Member(7002L, "b".repeat(64))));
        var time = LocalDateTime.of(2026, 12, 21, 10, 20);
        for (long id : new long[]{7001, 7002, 7003}) {
            req.setPqcSubmissionIdempotencyKey("pqc-task-" + id);
            req.setFeedbackSourceId(id);
            req.setRecordbookSourceId(id);
            req.setSignatureSnapshot(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                    java.util.Map.of("pqcProcessScope", scope, "signedAt", time.toString(), "pqcTaskId", id)));
            if (id == 7003) {
                assertThrows(ServiceException.class, () -> processPoolEventService.createPqcInspectionEvent(req));
                break;
            }
            var eventId = processPoolEventService.createPqcInspectionEvent(req);
            var event = processPoolEventMapper.selectById(eventId);
            assertEquals(scope, MesPqcProcessSignatureContext.fromSnapshot(event.getSignatureSnapshot()));
            assertEquals(time, event.getServerSubmitTime());
            assertEquals(req.getSignatureId(), pqcRecordMapper.selectByEventId(eventId).getSignatureId());
            var content = new com.alibaba.fastjson.JSONObject();
            content.put("cellValuesHash", scope.digest());
            content.put("reviewSourceId", req.getQaProcessId());
            org.junit.jupiter.api.Assertions.assertTrue(MesPqcProcessSignatureContext.matchesEvidence(event, 1L, content));
            content.put("cellValuesHash", "c".repeat(64));
            org.junit.jupiter.api.Assertions.assertFalse(MesPqcProcessSignatureContext.matchesEvidence(event, 1L, content));
        }
        assertEquals(2L, processPoolEventMapper.selectCount());
        assertEquals(2L, pqcRecordMapper.selectCount());
    }

    private static MesProcessPoolCreatePqcInspectionReqDTO validPqcReq() {
        Long actualEmployeeId = randomLongId();
        return MesProcessPoolCreatePqcInspectionReqDTO.builder()
                .workOrderId(randomLongId())
                .productionSubmitEventId(randomLongId())
                .pqcSubmissionIdempotencyKey("P0-PQC-" + randomLongId())
                .routeId(randomLongId())
                .qaProcessId(randomLongId())
                .actualEmployeeId(actualEmployeeId)
                .deviceAccountId(randomLongId())
                .deviceId(randomLongId())
                .workstationId(randomLongId())
                .templateType("PQC_SIMPLE")
                .feedbackSourceType("MES_PQC")
                .feedbackSourceId(randomLongId())
                .recordbookSourceType("MES_RECORDBOOK_ENTRY")
                .recordbookSourceId(randomLongId())
                .inspectionResult("SUCCESS")
                .rawPayload("{\"inspectionResult\":\"SUCCESS\"}")
                .signatureId(randomLongId())
                .signatureUserId(actualEmployeeId)
                .clientSubmitTime(LocalDateTime.of(2000, 1, 1, 8, 0))
                .build();
    }
}
