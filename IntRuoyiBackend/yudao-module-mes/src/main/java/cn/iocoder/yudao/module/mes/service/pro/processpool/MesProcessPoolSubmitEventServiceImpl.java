package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreateEventReqDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolQuantityFragmentCreateDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationCommandService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcProjectNotificationAfterCommit;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSignatureEvidenceService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSubmitSignatureContext;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Validated
public class MesProcessPoolSubmitEventServiceImpl implements MesProcessPoolSubmitEventService {

    private static final String FEEDBACK_SOURCE_TYPE = "MES_PRO_FEEDBACK";
    private static final String RECORDBOOK_SOURCE_TYPE = "MES_PRO_EDHR_RECORD_BOOK_EVENT";
    private static final String QUANTITY_TYPE_OUTPUT = "OUTPUT";
    private static final String QUANTITY_TYPE_LOSS = "LOSS";

    private final MesProcessPoolEventService eventService;
    private final MesReportAllocationCommandService reportAllocationCommandService;
    private final MesPqcProjectNotificationAfterCommit pqcNotifications;

    @Resource
    private MesProductionSignatureEvidenceService productionSignatureEvidenceService;

    public MesProcessPoolSubmitEventServiceImpl(MesProcessPoolEventService eventService,
                                                MesReportAllocationCommandService reportAllocationCommandService,
                                                MesPqcProjectNotificationAfterCommit pqcNotifications) {
        this.eventService = eventService;
        this.reportAllocationCommandService = reportAllocationCommandService;
        this.pqcNotifications = pqcNotifications;
    }

    @Override
    public Optional<MesProcessPoolSubmitEventResult> findExistingSubmitEvent(MesProcessPoolSubmitEventCreateReqBO reqBO) {
        return eventService.findExistingSubmitEvent(toLookupReq(reqBO));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSubmitEvent(MesProcessPoolSubmitEventCreateReqBO reqBO) {
        Long eventId = eventService.createEvent(toCreateEventReq(reqBO));
        if (!reqBO.isInternalOnly()) {
            pqcNotifications.schedule(reqBO.getActiveOrderId(), eventId);
        }
        return eventId;
    }

    @Override
    public void createInitialAllocation(Long eventId, Long activeOrderId, BigDecimal outputQuantity) {
        reportAllocationCommandService.createInitialAllocation(eventId, activeOrderId, outputQuantity);
    }

    private MesProcessPoolCreateEventReqDTO toLookupReq(MesProcessPoolSubmitEventCreateReqBO reqBO) {
        if (reqBO == null) {
            return null;
        }
        return MesProcessPoolCreateEventReqDTO.builder()
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .eventIdempotencyKey(reqBO.getProcessPoolSubmissionIdempotencyKey())
                .workOrderId(reqBO.getWorkOrderId())
                .routeId(reqBO.getRouteId())
                .routeProcessId(reqBO.getRouteProcessId())
                .processId(reqBO.getProcessId())
                .actualEmployeeId(reqBO.getActualEmployeeId())
                .deviceAccountId(reqBO.getDeviceAccountUserId())
                .deviceId(reqBO.getDeviceId())
                .workstationId(reqBO.getWorkstationId())
                .templateType(reqBO.getTemplateType())
                .build();
    }

    private MesProcessPoolCreateEventReqDTO toCreateEventReq(MesProcessPoolSubmitEventCreateReqBO reqBO) {
        if (reqBO == null) {
            return null;
        }
        return MesProcessPoolCreateEventReqDTO.builder()
                .eventType(reqBO.isInternalOnly() ? MesProProcessPoolEventDO.EVENT_TYPE_INTERNAL_SUBMIT
                        : MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .eventIdempotencyKey(reqBO.getProcessPoolSubmissionIdempotencyKey())
                .workOrderId(reqBO.getWorkOrderId())
                .routeId(reqBO.getRouteId())
                .routeProcessId(reqBO.getRouteProcessId())
                .processId(reqBO.getProcessId())
                .actualEmployeeId(reqBO.getActualEmployeeId())
                .deviceAccountId(reqBO.getDeviceAccountUserId())
                .deviceId(reqBO.getDeviceId())
                .workstationId(reqBO.getWorkstationId())
                .templateType(reqBO.getTemplateType())
                .feedbackSourceType(FEEDBACK_SOURCE_TYPE)
                .feedbackSourceId(reqBO.getFeedbackId())
                .recordbookEntryId(reqBO.getRecordbookEntryId())
                .recordbookSourceType(reqBO.getRecordbookEventId() == null ? null : RECORDBOOK_SOURCE_TYPE)
                .recordbookSourceId(reqBO.getRecordbookEventId())
                .rawPayload(toJsonOrNull(reqBO.getRawPayload()))
                .clientSubmitTime(reqBO.getSubmittedAt())
                .signatureId(reqBO.getSignatureId())
                .signatureUserId(reqBO.getSignatureEmployeeId())
                .signatureSnapshot(productionSignatureEvidenceService.snapshotForSubmission(
                        reqBO.getSignatureEmployeeId(), reqBO.getSignatureId(),
                        new MesProductionSubmitSignatureContext(reqBO.getActiveOrderId(), reqBO.getRouteProcessId(),
                                reqBO.getProcessId(), reqBO.getProcessPoolSubmissionIdempotencyKey())))
                .quantityFragments(reqBO.isInternalOnly() ? List.of() : buildQuantityFragments(reqBO))
                .build();
    }

    private List<MesProcessPoolQuantityFragmentCreateDTO> buildQuantityFragments(
            MesProcessPoolSubmitEventCreateReqBO reqBO) {
        List<MesProcessPoolQuantityFragmentCreateDTO> fragments = new ArrayList<>();
        addQuantityFragment(fragments, QUANTITY_TYPE_OUTPUT, reqBO.getOutputQuantity(), reqBO);
        addQuantityFragment(fragments, QUANTITY_TYPE_LOSS, reqBO.getLossQuantity(), reqBO);
        return fragments;
    }

    private void addQuantityFragment(List<MesProcessPoolQuantityFragmentCreateDTO> fragments,
                                     String sourceQuantityType,
                                     BigDecimal quantity,
                                     MesProcessPoolSubmitEventCreateReqBO reqBO) {
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) < 0) {
            return;
        }
        Map<String, Object> fragmentPayload = new LinkedHashMap<>();
        fragmentPayload.put("sourceQuantityType", sourceQuantityType);
        fragmentPayload.put("feedbackId", reqBO.getFeedbackId());
        fragmentPayload.put("recordbookEntryId", reqBO.getRecordbookEntryId());
        fragmentPayload.put("recordbookEventId", reqBO.getRecordbookEventId());
        fragmentPayload.put("equipmentParameters", reqBO.getEquipmentParameters());
        fragmentPayload.put("selectedDevices", reqBO.getSelectedDevices());
        fragmentPayload.put("deviceParameterReadings", reqBO.getDeviceParameterReadings());
        if (QUANTITY_TYPE_LOSS.equals(sourceQuantityType)) {
            fragmentPayload.put("lossDetails", reqBO.getLossDetails());
            fragmentPayload.put("lossReasonId", reqBO.getLossReasonId());
            fragmentPayload.put("lossReasonCodeSnapshot", reqBO.getLossReasonCodeSnapshot());
            fragmentPayload.put("lossReasonNameSnapshot", reqBO.getLossReasonNameSnapshot());
        }
        fragments.add(MesProcessPoolQuantityFragmentCreateDTO.builder()
                .sourceQuantityType(sourceQuantityType)
                .qualityStatus(sourceQuantityType)
                .totalQuantity(quantity)
                .rawPayload(JsonUtils.toJsonString(fragmentPayload))
                .build());
    }

    private String toJsonOrNull(Map<String, Object> payload) {
        return payload == null ? null : JsonUtils.toJsonString(payload);
    }
}
