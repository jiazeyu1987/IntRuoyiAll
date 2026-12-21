package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesPqcProcessSignatureContext;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolQuantityFragmentDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolQuantityFragmentMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreateEventReqDTO;
import cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesFrontlineParameterAuditResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreatePqcInspectionReqDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolQuantityFragmentCreateDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionReportManagementSummaryService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_PQC_RESULT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SIGNATURE_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SIGNATURE_EMPLOYEE_MISMATCH;

@Service
@Validated
public class MesProcessPoolEventServiceImpl implements MesProcessPoolEventService {

    @Resource
    private MesProProcessPoolMapper processPoolMapper;
    @Resource
    private MesProProcessPoolEventMapper processPoolEventMapper;
    @Resource
    private MesProProcessPoolQuantityFragmentMapper quantityFragmentMapper;
    @Resource
    private MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    @Resource
    private MesProductionReportManagementSummaryService reportManagementSummaryService;
    @Resource
    private MesProEdhrNonconformanceReviewService nonconformanceReviewService;

    @Override
    public Optional<MesProcessPoolSubmitEventResult> findExistingSubmitEvent(MesProcessPoolCreateEventReqDTO reqDTO) {
        requireSubmitLookupContext(reqDTO);
        MesProProcessPoolEventDO existing = processPoolEventMapper.selectSubmitByIdempotency(toLookupEvent(reqDTO));
        return Optional.ofNullable(existing).map(this::toSubmitEventResult);
    }

    @Override
    public Optional<Long> findExistingPqcInspectionEventId(MesProcessPoolCreatePqcInspectionReqDTO reqDTO) {
        return findExistingPqcInspectionEvent(reqDTO).map(MesProProcessPoolEventDO::getId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createEvent(MesProcessPoolCreateEventReqDTO reqDTO) {
        validateEventRequest(reqDTO);
        validateSignature(reqDTO.getActualEmployeeId(), reqDTO.getSignatureUserId());
        if (isProductionSubmit(reqDTO)) {
            Optional<MesProcessPoolSubmitEventResult> existing = findExistingSubmitEvent(reqDTO);
            if (existing.isPresent()) {
                return existing.get().getProcessPoolEventId();
            }
            if (reqDTO.getWorkOrderId() != null) {
                nonconformanceReviewService.ensureWorkOrderNotFrozen(reqDTO.getWorkOrderId(), "生产报工");
            }
        }
        var scope = MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(reqDTO.getEventType())
                ? MesPqcProcessSignatureContext.fromSnapshot(reqDTO.getSignatureSnapshot()) : null;
        LocalDateTime serverSubmitTime = scope == null ? LocalDateTime.now() : LocalDateTime.parse(
                com.alibaba.fastjson.JSONObject.parseObject(reqDTO.getSignatureSnapshot()).getString("signedAt"));
        Long memberTaskId = isStage1SimulationSubmission(reqDTO) ? null : validateSignatureScope(reqDTO, scope);
        MesProProcessPoolDO pool = getOrCreatePool(reqDTO, serverSubmitTime);
        MesProProcessPoolEventDO event = buildEvent(reqDTO, pool.getId(), serverSubmitTime);
        event.setPqcSignatureMemberTaskId(memberTaskId);
        reportManagementSummaryService.initializeProductionEvent(event);
        processPoolEventMapper.insert(event);

        createQuantityFragments(reqDTO, event);
        updatePoolAfterEvent(pool, event);
        return event.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPqcInspectionEvent(MesProcessPoolCreatePqcInspectionReqDTO reqDTO) {
        if (reqDTO == null) {
            throw missingContext("request");
        }
        validatePqcInspectionResult(reqDTO.getInspectionResult());
        Optional<MesProProcessPoolEventDO> existing = findExistingPqcInspectionEvent(reqDTO);
        if (existing.isPresent()) {
            return existing.get().getId();
        }
        nonconformanceReviewService.ensureWorkOrderNotFrozen(reqDTO.getWorkOrderId(), "PQC提交");

        Long eventId = createEvent(MesProcessPoolCreateEventReqDTO.builder()
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .eventIdempotencyKey(reqDTO.getPqcSubmissionIdempotencyKey())
                .workOrderId(reqDTO.getWorkOrderId())
                .routeId(reqDTO.getRouteId())
                .qaProcessId(reqDTO.getQaProcessId())
                .actualEmployeeId(reqDTO.getActualEmployeeId())
                .deviceAccountId(reqDTO.getDeviceAccountId())
                .deviceId(reqDTO.getDeviceId())
                .workstationId(reqDTO.getWorkstationId())
                .templateType(reqDTO.getTemplateType())
                .feedbackSourceType(reqDTO.getFeedbackSourceType())
                .feedbackSourceId(reqDTO.getFeedbackSourceId())
                .recordbookSourceType(reqDTO.getRecordbookSourceType())
                .recordbookSourceId(reqDTO.getRecordbookSourceId())
                .rawPayload(reqDTO.getRawPayload())
                .clientSubmitTime(reqDTO.getClientSubmitTime())
                .signatureId(reqDTO.getSignatureId())
                .signatureUserId(reqDTO.getSignatureUserId())
                .signatureSnapshot(reqDTO.getSignatureSnapshot())
                .simulated(reqDTO.getSimulated())
                .simulationStage(reqDTO.getSimulationStage())
                .simulationRunId(reqDTO.getSimulationRunId())
                .build());

        MesProProcessPoolEventDO event = processPoolEventMapper.selectById(eventId);
        MesProProcessPoolPqcRecordDO pqcRecord = MesProProcessPoolPqcRecordDO.builder()
                .poolId(event.getPoolId())
                .eventId(event.getId())
                .productionSubmitEventId(reqDTO.getProductionSubmitEventId())
                .workOrderId(event.getWorkOrderId())
                .routeId(event.getRouteId())
                .routeProcessId(event.getRouteProcessId())
                .processId(event.getProcessId())
                .qaProcessId(event.getQaProcessId())
                .actualEmployeeId(event.getActualEmployeeId())
                .signatureId(event.getSignatureId())
                .signatureUserId(event.getSignatureUserId())
                .inspectionResult(reqDTO.getInspectionResult())
                .serverSubmitTime(event.getServerSubmitTime())
                .rawPayload(reqDTO.getRawPayload())
                .simulated(reqDTO.getSimulated())
                .simulationStage(reqDTO.getSimulationStage())
                .simulationRunId(reqDTO.getSimulationRunId())
                .processInspectionAggregationStatus(
                        MesProProcessPoolPqcRecordDO.PROCESS_INSPECTION_AGGREGATION_STATUS_PENDING)
                .build();
        pqcRecordMapper.insert(pqcRecord);
        return eventId;
    }

    private void validateEventRequest(MesProcessPoolCreateEventReqDTO reqDTO) {
        if (reqDTO == null) {
            throw missingContext("request");
        }
        requireNotBlank(reqDTO.getEventType(), "eventType");
        requireNotBlank(reqDTO.getEventIdempotencyKey(), "eventIdempotencyKey");
        if (!isProductionSubmit(reqDTO)) {
            requirePositive(reqDTO.getWorkOrderId(), "workOrderId");
        }
        requirePositive(reqDTO.getRouteId(), "routeId");
        if (MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(reqDTO.getEventType())) {
            requirePositive(reqDTO.getQaProcessId(), "qaProcessId");
            if (reqDTO.getRouteProcessId() != null || reqDTO.getProcessId() != null) {
                throw missingContext("PQC事件不得使用MES路线工序身份");
            }
        } else {
            requirePositive(reqDTO.getRouteProcessId(), "routeProcessId");
            requirePositive(reqDTO.getProcessId(), "processId");
            if (reqDTO.getQaProcessId() != null) {
                throw missingContext("生产事件不得使用QA工序身份");
            }
        }
        requirePositive(reqDTO.getActualEmployeeId(), "actualEmployeeId");
        requireNotBlank(reqDTO.getTemplateType(), "templateType");
        requireNotBlank(reqDTO.getFeedbackSourceType(), "feedbackSourceType");
        requirePositive(reqDTO.getFeedbackSourceId(), "feedbackSourceId");
        if (isProductionSubmit(reqDTO)) {
            validateOptionalProductionRecordbookContext(reqDTO);
        } else {
            requireNotBlank(reqDTO.getRecordbookSourceType(), "recordbookSourceType");
            requirePositive(reqDTO.getRecordbookSourceId(), "recordbookSourceId");
        }
        requireNotBlank(reqDTO.getRawPayload(), "rawPayload");
        requirePositive(reqDTO.getSignatureId(), "signatureId");
        requirePositive(reqDTO.getSignatureUserId(), "signatureUserId");
        if (isProductionSubmit(reqDTO)) {
            requirePositive(reqDTO.getDeviceAccountId(), "deviceAccountId");
            requirePositive(reqDTO.getWorkstationId(), "workstationId");
        } else if (!MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(reqDTO.getEventType())) {
            requirePositive(reqDTO.getDeviceAccountId(), "deviceAccountId");
            requirePositive(reqDTO.getDeviceId(), "deviceId");
            requirePositive(reqDTO.getWorkstationId(), "workstationId");
        }
        validateQuantityFragments(reqDTO);
    }

    private void validateOptionalProductionRecordbookContext(MesProcessPoolCreateEventReqDTO reqDTO) {
        boolean hasAnyRecordbookContext = reqDTO.getRecordbookEntryId() != null
                || StrUtil.isNotBlank(reqDTO.getRecordbookSourceType())
                || reqDTO.getRecordbookSourceId() != null;
        if (!hasAnyRecordbookContext) {
            return;
        }
        requirePositive(reqDTO.getRecordbookEntryId(), "recordbookEntryId");
        requireNotBlank(reqDTO.getRecordbookSourceType(), "recordbookSourceType");
        requirePositive(reqDTO.getRecordbookSourceId(), "recordbookSourceId");
    }

    private void validateQuantityFragments(MesProcessPoolCreateEventReqDTO reqDTO) {
        if (CollUtil.isEmpty(reqDTO.getQuantityFragments())) {
            return;
        }
        for (MesProcessPoolQuantityFragmentCreateDTO fragment : reqDTO.getQuantityFragments()) {
            if (fragment == null) {
                throw missingContext("quantityFragments");
            }
            requireNotBlank(fragment.getSourceQuantityType(), "quantityFragments.sourceQuantityType");
            if (fragment.getTotalQuantity() == null || fragment.getTotalQuantity().compareTo(BigDecimal.ZERO) < 0) {
                throw missingContext("quantityFragments.totalQuantity");
            }
        }
    }

    private void validateSignature(Long actualEmployeeId, Long signatureUserId) {
        if (!Objects.equals(actualEmployeeId, signatureUserId)) {
            throw exception(PRO_PROCESS_POOL_SIGNATURE_EMPLOYEE_MISMATCH);
        }
    }

    // Matches the nullable checked_signature_id key in the event table.
    private boolean isStage1SimulationSubmission(MesProcessPoolCreateEventReqDTO request) {
        return Boolean.TRUE.equals(request.getSimulated()) && "STAGE1".equals(request.getSimulationStage())
                && ((isProductionSubmit(request) && "SIMULATED_PRODUCTION_SUBMIT".equals(request.getTemplateType()))
                    || (MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(request.getEventType())
                        && "SIMULATED_PQC_INSPECTION".equals(request.getTemplateType())));
    }

    // 每份签名只有第一条事件占用主键位。其他任务必须与首条事件的签名范围完全一致。
    private Long validateSignatureScope(MesProcessPoolCreateEventReqDTO request, MesPqcProcessSignatureContext scope) {
        var first = processPoolEventMapper.selectBySignatureId(request.getSignatureId());
        if (scope == null) {
            if (first != null) throw exception(PRO_PROCESS_POOL_SIGNATURE_DUPLICATE, request.getSignatureId());
            return null;
        }
        Long taskId = request.getFeedbackSourceId();
        if (!"MES_PQC_INSPECTION_TASK".equals(request.getFeedbackSourceType())
                || !Objects.equals(request.getQaProcessId(), scope.qaProcessId())
                || !Objects.equals(taskId, request.getRecordbookSourceId())
                || !Objects.equals(request.getFeedbackSourceType(), request.getRecordbookSourceType())
                || scope.tasks().stream().noneMatch(member -> member.taskId().equals(taskId))) {
            throw missingContext("pqcProcess.signatureScope");
        }
        Long firstTask = scope.tasks().get(0).taskId();
        if (first == null && firstTask.equals(taskId)) return null;
        if (first == null || firstTask.equals(taskId) || !firstTask.equals(first.getFeedbackSourceId())
                || !scope.covers(first) || !scope.equals(MesPqcProcessSignatureContext.fromSnapshot(first.getSignatureSnapshot()))
                || !Objects.equals(first.getWorkOrderId(), request.getWorkOrderId())
                || !Objects.equals(first.getRouteId(), request.getRouteId())
                || !Objects.equals(first.getDeviceAccountId(), request.getDeviceAccountId())
                || !Objects.equals(first.getSignatureUserId(), request.getSignatureUserId())) {
            throw exception(PRO_PROCESS_POOL_SIGNATURE_DUPLICATE, request.getSignatureId());
        }
        return taskId;
    }

    private void validatePqcInspectionResult(String inspectionResult) {
        if (!MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS.equals(inspectionResult)
                && !MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE.equals(inspectionResult)) {
            throw exception(PRO_PROCESS_POOL_PQC_RESULT_INVALID, inspectionResult);
        }
    }

    private MesProProcessPoolDO getOrCreatePool(MesProcessPoolCreateEventReqDTO reqDTO, LocalDateTime serverSubmitTime) {
        MesProProcessPoolDO pool = MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(reqDTO.getEventType())
                ? processPoolMapper.selectByQaContextForUpdate(reqDTO.getWorkOrderId(), reqDTO.getRouteId(),
                reqDTO.getQaProcessId())
                : processPoolMapper.selectByContextForUpdate(reqDTO.getWorkOrderId(), reqDTO.getRouteId(),
                reqDTO.getRouteProcessId(), reqDTO.getProcessId(), reqDTO.getDeviceId(), reqDTO.getWorkstationId());
        if (pool != null) {
            return pool;
        }
        pool = MesProProcessPoolDO.builder()
                .workOrderId(reqDTO.getWorkOrderId())
                .routeId(reqDTO.getRouteId())
                .routeProcessId(reqDTO.getRouteProcessId())
                .processId(reqDTO.getProcessId())
                .qaProcessId(reqDTO.getQaProcessId())
                .deviceId(reqDTO.getDeviceId())
                .workstationId(reqDTO.getWorkstationId())
                .poolStatus(MesProProcessPoolDO.STATUS_ACTIVE)
                .latestSubmitTime(serverSubmitTime)
                .totalEventCount(0)
                .lastActualEmployeeId(reqDTO.getActualEmployeeId())
                .build();
        processPoolMapper.insert(pool);
        return pool;
    }

    private MesProProcessPoolEventDO buildEvent(MesProcessPoolCreateEventReqDTO reqDTO, Long poolId,
                                                LocalDateTime serverSubmitTime) {
        return MesProProcessPoolEventDO.builder()
                .poolId(poolId)
                .eventType(reqDTO.getEventType())
                .eventIdempotencyKey(reqDTO.getEventIdempotencyKey())
                .workOrderId(reqDTO.getWorkOrderId())
                .routeId(reqDTO.getRouteId())
                .routeProcessId(reqDTO.getRouteProcessId())
                .processId(reqDTO.getProcessId())
                .qaProcessId(reqDTO.getQaProcessId())
                .actualEmployeeId(reqDTO.getActualEmployeeId())
                .deviceAccountId(reqDTO.getDeviceAccountId())
                .deviceId(reqDTO.getDeviceId())
                .workstationId(reqDTO.getWorkstationId())
                .templateType(reqDTO.getTemplateType())
                .feedbackSourceType(reqDTO.getFeedbackSourceType())
                .feedbackSourceId(reqDTO.getFeedbackSourceId())
                .recordbookEntryId(reqDTO.getRecordbookEntryId())
                .recordbookSourceType(reqDTO.getRecordbookSourceType())
                .recordbookSourceId(reqDTO.getRecordbookSourceId())
                .rawPayload(reqDTO.getRawPayload())
                .serverSubmitTime(serverSubmitTime)
                .signatureId(reqDTO.getSignatureId())
                .signatureUserId(reqDTO.getSignatureUserId())
                .signatureSnapshot(reqDTO.getSignatureSnapshot())
                .simulated(reqDTO.getSimulated())
                .simulationStage(reqDTO.getSimulationStage())
                .simulationRunId(reqDTO.getSimulationRunId())
                .build();
    }

    private MesProProcessPoolEventDO toLookupEvent(MesProcessPoolCreateEventReqDTO reqDTO) {
        return MesProProcessPoolEventDO.builder()
                .eventIdempotencyKey(reqDTO.getEventIdempotencyKey())
                .workOrderId(reqDTO.getWorkOrderId())
                .routeId(reqDTO.getRouteId())
                .routeProcessId(reqDTO.getRouteProcessId())
                .processId(reqDTO.getProcessId())
                .qaProcessId(reqDTO.getQaProcessId())
                .actualEmployeeId(reqDTO.getActualEmployeeId())
                .deviceAccountId(reqDTO.getDeviceAccountId())
                .deviceId(reqDTO.getDeviceId())
                .workstationId(reqDTO.getWorkstationId())
                .build();
    }

    private MesProcessPoolSubmitEventResult toSubmitEventResult(MesProProcessPoolEventDO event) {
        Map<?, ?> payload = StrUtil.isBlank(event.getRawPayload()) ? null
                : JsonUtils.parseObject(event.getRawPayload(), Map.class);
        Object identityDomain = payload == null ? null : payload.get("signatureIdentityDomain");
        return new MesProcessPoolSubmitEventResult()
                .setSignatureIdentityDomain(identityDomain instanceof String ? (String) identityDomain : null)
                .setFeedbackId(event.getFeedbackSourceId())
                .setRecordbookEntryId(event.getRecordbookEntryId())
                .setRecordbookEventId(event.getRecordbookSourceId())
                .setProcessPoolEventId(event.getId())
                .setParameterAuditResult(readParameterAudit(event.getRawPayload()));
    }

    private MesFrontlineParameterAuditResult readParameterAudit(String rawPayload) {
        if (StrUtil.isBlank(rawPayload)) {
            return null;
        }
        Map<?, ?> payload = JsonUtils.parseObject(rawPayload, Map.class);
        Object parameterAudit = payload == null ? null : payload.get("parameterAudit");
        return parameterAudit == null ? null : JsonUtils.parseObject(
                JsonUtils.toJsonString(parameterAudit), MesFrontlineParameterAuditResult.class);
    }

    private void requireSubmitLookupContext(MesProcessPoolCreateEventReqDTO reqDTO) {
        if (reqDTO == null) {
            throw missingContext("request");
        }
        if (!isProductionSubmit(reqDTO)) {
            throw missingContext("eventType");
        }
        requireNotBlank(reqDTO.getEventIdempotencyKey(), "eventIdempotencyKey");
        requirePositive(reqDTO.getRouteId(), "routeId");
        requirePositive(reqDTO.getRouteProcessId(), "routeProcessId");
        requirePositive(reqDTO.getProcessId(), "processId");
        requirePositive(reqDTO.getActualEmployeeId(), "actualEmployeeId");
        requirePositive(reqDTO.getDeviceAccountId(), "deviceAccountId");
        requirePositive(reqDTO.getWorkstationId(), "workstationId");
    }

    private Optional<MesProProcessPoolEventDO> findExistingPqcInspectionEvent(
            MesProcessPoolCreatePqcInspectionReqDTO reqDTO) {
        requirePqcLookupContext(reqDTO);
        MesProProcessPoolEventDO existing = processPoolEventMapper.selectPqcByIdempotency(toPqcLookupEvent(reqDTO));
        if (existing == null) {
            return Optional.empty();
        }
        MesProProcessPoolPqcRecordDO pqcRecord = pqcRecordMapper.selectByEventId(existing.getId());
        if (pqcRecord == null) {
            throw missingContext("pqcRecord.eventId");
        }
        return Optional.of(existing);
    }

    private MesProProcessPoolEventDO toPqcLookupEvent(MesProcessPoolCreatePqcInspectionReqDTO reqDTO) {
        return MesProProcessPoolEventDO.builder()
                .eventIdempotencyKey(reqDTO.getPqcSubmissionIdempotencyKey())
                .workOrderId(reqDTO.getWorkOrderId())
                .routeId(reqDTO.getRouteId())
                .routeProcessId(reqDTO.getRouteProcessId())
                .processId(reqDTO.getProcessId())
                .qaProcessId(reqDTO.getQaProcessId())
                .actualEmployeeId(reqDTO.getActualEmployeeId())
                .deviceAccountId(reqDTO.getDeviceAccountId())
                .deviceId(reqDTO.getDeviceId())
                .workstationId(reqDTO.getWorkstationId())
                .feedbackSourceType(reqDTO.getFeedbackSourceType())
                .feedbackSourceId(reqDTO.getFeedbackSourceId())
                .build();
    }

    private void requirePqcLookupContext(MesProcessPoolCreatePqcInspectionReqDTO reqDTO) {
        if (reqDTO == null) {
            throw missingContext("request");
        }
        requireNotBlank(reqDTO.getPqcSubmissionIdempotencyKey(), "pqcSubmissionIdempotencyKey");
        requirePositive(reqDTO.getWorkOrderId(), "workOrderId");
        requirePositive(reqDTO.getRouteId(), "routeId");
        requirePositive(reqDTO.getQaProcessId(), "qaProcessId");
        if (reqDTO.getRouteProcessId() != null || reqDTO.getProcessId() != null) {
            throw missingContext("PQC事件不得使用MES路线工序身份");
        }
        requirePositive(reqDTO.getActualEmployeeId(), "actualEmployeeId");
        requirePqcDeviceContext(reqDTO);
        requireNotBlank(reqDTO.getFeedbackSourceType(), "feedbackSourceType");
        requirePositive(reqDTO.getFeedbackSourceId(), "feedbackSourceId");
        requireNotBlank(reqDTO.getRecordbookSourceType(), "recordbookSourceType");
        requirePositive(reqDTO.getRecordbookSourceId(), "recordbookSourceId");
    }

    private void requirePqcDeviceContext(MesProcessPoolCreatePqcInspectionReqDTO reqDTO) {
        // Task-based PQC records the authenticated operator without a production device/workstation.
        if (reqDTO.getDeviceAccountId() != null) {
            requirePositive(reqDTO.getDeviceAccountId(), "deviceAccountId");
        }
        boolean hasAnyDeviceContext = reqDTO.getDeviceId() != null
                || reqDTO.getWorkstationId() != null;
        if (!hasAnyDeviceContext) {
            return;
        }
        requirePositive(reqDTO.getDeviceAccountId(), "deviceAccountId");
        requirePositive(reqDTO.getDeviceId(), "deviceId");
        requirePositive(reqDTO.getWorkstationId(), "workstationId");
    }

    private boolean isProductionSubmit(MesProcessPoolCreateEventReqDTO reqDTO) {
        return reqDTO != null
                && Objects.equals(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT, reqDTO.getEventType());
    }

    private void createQuantityFragments(MesProcessPoolCreateEventReqDTO reqDTO, MesProProcessPoolEventDO event) {
        if (CollUtil.isEmpty(reqDTO.getQuantityFragments())) {
            return;
        }
        if (!isProductionSubmit(reqDTO)) {
            throw missingContext("quantityFragments.productionSubmitEventId");
        }
        for (MesProcessPoolQuantityFragmentCreateDTO fragment : reqDTO.getQuantityFragments()) {
            MesProProcessPoolQuantityFragmentDO fragmentDO = MesProProcessPoolQuantityFragmentDO.builder()
                    .poolId(event.getPoolId())
                    .eventId(event.getId())
                    .productionSubmitEventId(event.getId())
                    .workOrderId(event.getWorkOrderId())
                    .routeId(event.getRouteId())
                    .routeProcessId(event.getRouteProcessId())
                    .processId(event.getProcessId())
                    .sourceQuantityType(fragment.getSourceQuantityType())
                    .qualityStatus(fragment.getQualityStatus())
                    .totalQuantity(fragment.getTotalQuantity())
                    .allocatedQuantity(BigDecimal.ZERO)
                    .availableQuantity(fragment.getTotalQuantity())
                    .allocationStatus(MesProProcessPoolQuantityFragmentDO.ALLOCATION_STATUS_AVAILABLE)
                    .locked(Boolean.FALSE)
                    .rawPayload(fragment.getRawPayload())
                    .simulated(fragment.getSimulated())
                    .simulationStage(fragment.getSimulationStage())
                    .simulationRunId(fragment.getSimulationRunId())
                    .build();
            quantityFragmentMapper.insert(fragmentDO);
        }
    }

    private void updatePoolAfterEvent(MesProProcessPoolDO pool, MesProProcessPoolEventDO event) {
        Integer currentCount = pool.getTotalEventCount() == null ? 0 : pool.getTotalEventCount();
        MesProProcessPoolDO update = new MesProProcessPoolDO()
                .setId(pool.getId())
                .setLatestEventId(event.getId())
                .setLatestSubmitTime(event.getServerSubmitTime())
                .setTotalEventCount(currentCount + 1)
                .setLastActualEmployeeId(event.getActualEmployeeId());
        processPoolMapper.updateById(update);
    }

    private void requirePositive(Long value, String fieldName) {
        if (value == null || value <= 0) {
            throw missingContext(fieldName);
        }
    }

    private void requireNotBlank(String value, String fieldName) {
        if (StrUtil.isBlank(value)) {
            throw missingContext(fieldName);
        }
    }

    private RuntimeException missingContext(String fieldName) {
        return exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, fieldName);
    }
}
