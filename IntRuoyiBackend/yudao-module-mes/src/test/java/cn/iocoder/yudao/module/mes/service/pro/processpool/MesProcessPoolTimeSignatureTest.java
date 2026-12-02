package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreateEventReqDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionReportManagementSummaryService;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SIGNATURE_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SIGNATURE_EMPLOYEE_MISMATCH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import(MesProcessPoolEventServiceImpl.class)
class MesProcessPoolTimeSignatureTest extends BaseDbUnitTest {

    @Resource
    private MesProcessPoolEventService processPoolEventService;

    @Resource
    private MesProProcessPoolEventMapper processPoolEventMapper;
    @MockitoBean
    private MesProductionReportManagementSummaryService reportManagementSummaryService;
    @MockitoBean
    private MesProEdhrNonconformanceReviewService nonconformanceReviewService;

    @Test
    void shouldUseServerSubmitTimeAndKeepActualEmployeeAsSignatureSubject() {
        LocalDateTime clientTime = LocalDateTime.of(2000, 1, 1, 8, 0);
        MesProcessPoolCreateEventReqDTO req = validEventReq();
        req.setClientSubmitTime(clientTime);
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);

        Long eventId = processPoolEventService.createEvent(req);

        LocalDateTime after = LocalDateTime.now().plusSeconds(1);
        MesProProcessPoolEventDO event = processPoolEventMapper.selectById(eventId);
        assertFalse(clientTime.equals(event.getServerSubmitTime()));
        assertTrue(!event.getServerSubmitTime().isBefore(before) && !event.getServerSubmitTime().isAfter(after));
        assertEquals(req.getActualEmployeeId(), event.getSignatureUserId());
    }

    @Test
    void shouldRejectSignatureEmployeeMismatch() {
        MesProcessPoolCreateEventReqDTO req = validEventReq();
        req.setSignatureUserId(randomLongId());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> processPoolEventService.createEvent(req));

        assertEquals(PRO_PROCESS_POOL_SIGNATURE_EMPLOYEE_MISMATCH.getCode(), ex.getCode());
        assertEquals(0L, processPoolEventMapper.selectCount());
    }

    @Test
    void shouldRejectDuplicateSignature() {
        MesProcessPoolCreateEventReqDTO first = validEventReq();
        Long signatureId = randomLongId();
        first.setSignatureId(signatureId);
        MesProcessPoolCreateEventReqDTO second = validEventReq();
        second.setSignatureId(signatureId);

        processPoolEventService.createEvent(first);
        ServiceException ex = assertThrows(ServiceException.class,
                () -> processPoolEventService.createEvent(second));

        assertEquals(PRO_PROCESS_POOL_SIGNATURE_DUPLICATE.getCode(), ex.getCode());
        assertEquals(1L, processPoolEventMapper.selectCount());
    }

    @Test
    void stage1SubmissionsDoNotClaimOrRequireAnUnusedFormalSignatureNumber() {
        for (String template : new String[]{"SIMULATED_PRODUCTION_SUBMIT", "PRODUCTION_SIMPLE", "SIMULATED_PQC_INSPECTION"}) {
            var request = validEventReq();
            request.setSignatureId(180L);
            request.setTemplateType(template);
            if (template.startsWith("SIMULATED_")) {
                request.setSimulated(true);
                request.setSimulationStage("STAGE1");
            }
            if ("SIMULATED_PQC_INSPECTION".equals(template)) {
                request.setEventType("PQC_INSPECTION");
                request.setRouteProcessId(null);
                request.setProcessId(null);
                request.setQaProcessId(randomLongId());
            }
            processPoolEventService.createEvent(request);
        }
        var duplicate = validEventReq();
        duplicate.setSignatureId(180L);
        assertEquals(PRO_PROCESS_POOL_SIGNATURE_DUPLICATE.getCode(), assertThrows(ServiceException.class,
                () -> processPoolEventService.createEvent(duplicate)).getCode());
        assertEquals(3L, processPoolEventMapper.selectCount());
    }

    private static MesProcessPoolCreateEventReqDTO validEventReq() {
        Long actualEmployeeId = randomLongId();
        return MesProcessPoolCreateEventReqDTO.builder()
                .eventType("PRODUCTION_SUBMIT")
                .eventIdempotencyKey("P0-SUBMIT-" + randomLongId())
                .workOrderId(randomLongId())
                .routeId(randomLongId())
                .routeProcessId(randomLongId())
                .processId(randomLongId())
                .actualEmployeeId(actualEmployeeId)
                .deviceAccountId(randomLongId())
                .deviceId(randomLongId())
                .workstationId(randomLongId())
                .templateType("PRODUCTION_SIMPLE")
                .feedbackSourceType("MES_PRO_FEEDBACK")
                .feedbackSourceId(randomLongId())
                .recordbookEntryId(randomLongId())
                .recordbookSourceType("MES_RECORDBOOK_ENTRY")
                .recordbookSourceId(randomLongId())
                .rawPayload("{\"outputQuantity\":10}")
                .signatureId(randomLongId())
                .signatureUserId(actualEmployeeId)
                .signatureSnapshot("{\"method\":\"E_SIGN\"}")
                .build();
    }
}
