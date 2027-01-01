package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreateEventReqDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationCommandService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcProjectNotificationAfterCommit;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSignatureEvidenceService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProcessPoolSubmitEventServiceAdapterTest {

    @Mock
    private MesProcessPoolEventService eventService;
    @Mock
    private MesReportAllocationCommandService reportAllocationCommandService;
    @Mock
    private MesProductionSignatureEvidenceService signatureEvidenceService;
    @Mock
    private MesPqcProjectNotificationAfterCommit pqcNotifications;

    private MesProcessPoolSubmitEventService submitEventService;

    @BeforeEach
    void setUp() {
        submitEventService = new MesProcessPoolSubmitEventServiceImpl(eventService, reportAllocationCommandService, pqcNotifications);
        ReflectionTestUtils.setField(submitEventService, "productionSignatureEvidenceService", signatureEvidenceService);
    }

    @Test
    void shouldMapFrontlineSubmitEventToFormalProcessPoolEvent() {
        when(eventService.createEvent(org.mockito.ArgumentMatchers.any())).thenReturn(801L);
        String verifiedSnapshot = "{\"authority\":\"UNIFIED_SYSTEM_USER\",\"signatureId\":4001}";
        when(signatureEvidenceService.snapshotForSubmission(3001L, 4001L,
                new MesProductionSubmitSignatureContext(81L, 71L, 31L, "P0-SUBMIT-F2-20260730-001")))
                .thenReturn(verifiedSnapshot);
        Map<String, Object> rawPayload = new LinkedHashMap<>();
        rawPayload.put("templateType", "PRODUCTION_SIMPLE");
        rawPayload.put("fieldPressure", new BigDecimal("50.000"));

        Long eventId = submitEventService.createSubmitEvent(new MesProcessPoolSubmitEventCreateReqBO()
                .setFeedbackId(501L)
                .setProcessPoolSubmissionIdempotencyKey("P0-SUBMIT-F2-20260730-001")
                .setRecordbookEntryId(701L)
                .setRecordbookEventId(702L)
                .setWorkOrderId(41L)
                .setActiveOrderId(81L)
                .setTaskId(51L)
                .setRouteId(21L)
                .setRouteProcessId(71L)
                .setProcessId(31L)
                .setWorkstationId(11L)
                .setDeviceId(601L)
                .setDeviceAccountUserId(9001L)
                .setActualEmployeeId(3001L)
                .setSignatureEmployeeId(3001L)
                .setSignatureId(4001L)
                .setTemplateType("PRODUCTION_SIMPLE")
                .setOutputQuantity(new BigDecimal("100.500"))
                .setLossQuantity(new BigDecimal("2.500"))
                .setEquipmentParameters(Map.of("pressure", new BigDecimal("50.000")))
                .setRawPayload(rawPayload)
                .setSubmittedAt(LocalDateTime.of(2026, 7, 30, 9, 0)));

        assertEquals(801L, eventId);
        verify(pqcNotifications).schedule(81L, 801L);
        ArgumentCaptor<MesProcessPoolCreateEventReqDTO> captor =
                ArgumentCaptor.forClass(MesProcessPoolCreateEventReqDTO.class);
        verify(eventService).createEvent(captor.capture());
        MesProcessPoolCreateEventReqDTO dto = captor.getValue();
        assertEquals(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT, dto.getEventType());
        assertEquals("P0-SUBMIT-F2-20260730-001", dto.getEventIdempotencyKey());
        assertEquals(41L, dto.getWorkOrderId());
        assertEquals(21L, dto.getRouteId());
        assertEquals(71L, dto.getRouteProcessId());
        assertEquals(31L, dto.getProcessId());
        assertEquals(9001L, dto.getDeviceAccountId());
        assertEquals(3001L, dto.getActualEmployeeId());
        assertEquals(3001L, dto.getSignatureUserId());
        assertEquals(4001L, dto.getSignatureId());
        assertNotNull(dto.getSignatureSnapshot(),
                "A formal production event must freeze verified signature evidence, not only a signature ID");
        assertEquals(verifiedSnapshot, dto.getSignatureSnapshot());
        verify(signatureEvidenceService).snapshotForSubmission(3001L, 4001L,
                new MesProductionSubmitSignatureContext(81L, 71L, 31L, "P0-SUBMIT-F2-20260730-001"));
        assertEquals("MES_PRO_FEEDBACK", dto.getFeedbackSourceType());
        assertEquals(501L, dto.getFeedbackSourceId());
        assertEquals(701L, dto.getRecordbookEntryId());
        assertEquals("MES_PRO_EDHR_RECORD_BOOK_EVENT", dto.getRecordbookSourceType());
        assertEquals(702L, dto.getRecordbookSourceId());
        assertTrue(dto.getRawPayload().contains("\"fieldPressure\""));
        assertNotNull(dto.getQuantityFragments());
        assertEquals(2, dto.getQuantityFragments().size());
        assertEquals("OUTPUT", dto.getQuantityFragments().get(0).getSourceQuantityType());
        assertEquals(0, new BigDecimal("100.500")
                .compareTo(dto.getQuantityFragments().get(0).getTotalQuantity()));
        assertFalse(dto.getQuantityFragments().get(0).getRawPayload().contains("previousProcessInputQuantity"));
        assertEquals("LOSS", dto.getQuantityFragments().get(1).getSourceQuantityType());
        assertEquals(0, new BigDecimal("2.500")
                .compareTo(dto.getQuantityFragments().get(1).getTotalQuantity()));
        assertFalse(dto.getQuantityFragments().get(1).getRawPayload().contains("previousProcessInputQuantity"));
        assertFalse(Arrays.stream(MesProcessPoolSubmitEventCreateReqBO.class.getDeclaredFields())
                .anyMatch(field -> "previousProcessInputQuantity".equals(field.getName())));
    }

    @Test
    void intermediateReportKeepsEvidenceButHasNoOutputOrLossFragmentsAndNoPqcNotice() {
        when(eventService.createEvent(org.mockito.ArgumentMatchers.any())).thenReturn(802L);
        when(signatureEvidenceService.snapshotForSubmission(3001L, 4001L,
                new MesProductionSubmitSignatureContext(81L, 71L, 31L, "INTERNAL-01"))).thenReturn("signed");
        var request = new MesProcessPoolSubmitEventCreateReqBO().setInternalOnly(true)
                .setActiveOrderId(81L).setRouteProcessId(71L).setProcessId(31L).setSignatureEmployeeId(3001L)
                .setSignatureId(4001L).setProcessPoolSubmissionIdempotencyKey("INTERNAL-01").setFeedbackId(501L)
                .setOutputQuantity(BigDecimal.TEN).setLossQuantity(BigDecimal.ONE)
                .setRawPayload(Map.of("outputQuantity", 10, "lossQuantity", 1, "internalProcess",
                        Map.of("sequence", 1, "name", "压活塞", "count", 4)));
        assertEquals(802L, submitEventService.createSubmitEvent(request));
        var capture = ArgumentCaptor.forClass(MesProcessPoolCreateEventReqDTO.class);
        verify(eventService).createEvent(capture.capture());
        var event = capture.getValue();
        assertEquals("INTERNAL_SUBMIT", event.getEventType());
        assertEquals("signed", event.getSignatureSnapshot());
        assertEquals(501L, event.getFeedbackSourceId());
        assertTrue(event.getQuantityFragments().isEmpty());
        assertEquals(10, com.alibaba.fastjson.JSON.parseObject(event.getRawPayload()).getIntValue("outputQuantity"));
        org.mockito.Mockito.verifyNoInteractions(pqcNotifications, reportAllocationCommandService);
    }

    @Test
    void shouldDelegateInitialAllocationWithoutChangingSelectedOrderOrQuantity() {
        submitEventService.createInitialAllocation(801L, 81L, new BigDecimal("100.500"));

        verify(reportAllocationCommandService).createInitialAllocation(
                801L, 81L, new BigDecimal("100.500"));
    }

    @Test
    void shouldNotPersistProductionEventWhenFormalSignatureVerificationFails() {
        when(signatureEvidenceService.snapshotForSubmission(3001L, 4001L,
                new MesProductionSubmitSignatureContext(81L, 71L, 31L, "submit-bad-evidence")))
                .thenThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                        MesProductionSignatureEvidenceService.EVIDENCE_INVALID));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> submitEventService.createSubmitEvent(new MesProcessPoolSubmitEventCreateReqBO()
                        .setActiveOrderId(81L).setRouteProcessId(71L).setProcessId(31L)
                        .setProcessPoolSubmissionIdempotencyKey("submit-bad-evidence")
                        .setSignatureEmployeeId(3001L).setSignatureId(4001L)));
        verify(eventService, never()).createEvent(org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.verifyNoInteractions(pqcNotifications);
    }
}
