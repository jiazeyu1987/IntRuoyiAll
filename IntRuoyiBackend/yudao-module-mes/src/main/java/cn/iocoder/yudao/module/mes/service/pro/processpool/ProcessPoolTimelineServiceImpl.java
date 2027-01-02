package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSubmissionReviewExpectedContext;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.monitor.TracerUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineDetailRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineEventRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelinePageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackMaterialDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineEventReadDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineReportAllocationReadDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineSignatureReadDO;
import cn.iocoder.yudao.module.mes.service.qa.regulation.QaProcessDisplayName;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_TEAM_TARGET_SCOPE_DENIED;

@Service
@Validated
@Slf4j
public class ProcessPoolTimelineServiceImpl implements ProcessPoolTimelineService {

    private static final String PAGE_REQUEST_REQUIRED_MESSAGE = "工序池时间轴查询参数不能为空";
    private static final TypeReference<Map<String, Object>> PAYLOAD_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<ProcessPoolTimelineEventRespVO.LossDetailRespVO>> LOSS_DETAIL_TYPE =
            new TypeReference<>() {
            };
    private static final TypeReference<List<ProcessPoolTimelineEventRespVO.MaterialDetailRespVO>> MATERIAL_DETAIL_TYPE =
            new TypeReference<>() {
            };
    private static final TypeReference<List<ProcessPoolTimelineEventRespVO.SelectedDeviceRespVO>> SELECTED_DEVICE_LIST_TYPE =
            new TypeReference<>() {
            };
    private static final TypeReference<List<ProcessPoolTimelineEventRespVO.DeviceParameterReadingRespVO>>
            DEVICE_PARAMETER_READING_TYPE = new TypeReference<>() {
            };

    @jakarta.annotation.Resource
    private TimelineReviewEvidenceReader reviewEvidenceReader;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesInternalProductionReview internalReview;

    private final MesProProcessPoolTimelineReadMapper timelineReadMapper;

    public ProcessPoolTimelineServiceImpl(MesProProcessPoolTimelineReadMapper timelineReadMapper) {
        this.timelineReadMapper = timelineReadMapper;
    }

    @Override
    public PageResult<ProcessPoolTimelineEventRespVO> getTimelinePage(ProcessPoolTimelinePageReqVO reqVO) {
        String traceId = TracerUtils.getTraceId();
        long totalStartedAt = System.nanoTime();
        boolean pqc = reqVO != null && MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(reqVO.getEventType());
        log.info("pqc_submission_list stage=REQUEST_BEGIN traceId={} pqc={} pageNo={} pageSize={}", traceId, pqc,
                reqVO == null ? null : reqVO.getPageNo(), reqVO == null ? null : reqVO.getPageSize());
        prepareSubmitDateWindow(reqVO);
        var filters = cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.wrapper(reqVO,
                cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesSubmissionListFilters.FIELDS);
        boolean workbench = reqVO.productionWorkbench();
        Long total = workbench ? null : countTimeline(reqVO, filters, traceId, pqc);
        if (!workbench && total == 0L) {
            log.info("pqc_submission_list stage=REQUEST_END traceId={} pqc={} elapsedMs={} rowCount=0 total={}", traceId,
                    pqc, elapsedMs(totalStartedAt), total);
            return new PageResult<>(Collections.emptyList(), 0L);
        }
        long stageStartedAt = System.nanoTime();
        log.info("pqc_submission_list stage=PAGE_BEGIN traceId={} pqc={} pageNo={} pageSize={}", traceId, pqc,
                reqVO.getPageNo(), reqVO.getPageSize());
        List<ProcessPoolTimelineEventRespVO> list;
        try {
            List<ProcessPoolTimelineEventReadDO> rows = timelineReadMapper.selectTimelinePage(reqVO, filters);
            if (workbench) {
                // An empty later page carries no window count (e.g. after the last approval).
                if (rows.isEmpty()) {
                    total = reqVO.getPageNo() == 1 ? 0L : countTimeline(reqVO, filters, traceId, false);
                } else {
                    total = Objects.requireNonNull(rows.get(0).getWorkbenchTotal(), "报工管理分页缺少匹配总数");
                }
            }
            list = rows.stream().map(this::toEventRespVO).toList();
            log.info("pqc_submission_list stage=PAGE_END traceId={} pqc={} elapsedMs={} rowCount={}", traceId, pqc,
                    elapsedMs(stageStartedAt), list.size());
        } catch (RuntimeException exception) {
            log.error("pqc_submission_list stage=PAGE_FAILURE traceId={} pqc={} elapsedMs={} exceptionType={}", traceId,
                    pqc, elapsedMs(stageStartedAt), exception.getClass().getName());
            throw exception;
        }
        if (list.isEmpty()) {
            log.info("pqc_submission_list stage=REQUEST_END traceId={} pqc={} elapsedMs={} rowCount=0 total={}", traceId,
                    pqc, elapsedMs(totalStartedAt), total);
            return new PageResult<>(list, total);
        }
        stageStartedAt = System.nanoTime();
        log.info("pqc_submission_list stage=ENRICH_BEGIN traceId={} pqc={} rowCount={}", traceId, pqc, list.size());
        try {
            list = enrichPqcSubmissionGroupRows(reqVO, list);
        } catch (RuntimeException exception) {
            log.error("pqc_submission_list stage=ENRICH_FAILURE traceId={} pqc={} elapsedMs={} exceptionType={}", traceId,
                    pqc, elapsedMs(stageStartedAt), exception.getClass().getName());
            throw exception;
        }
        log.info("pqc_submission_list stage=ENRICH_END traceId={} pqc={} elapsedMs={} rowCount={}", traceId, pqc,
                elapsedMs(stageStartedAt), list.size());
        fillSignatures(list);
        stageStartedAt = System.nanoTime();
        log.info("pqc_submission_list stage=MATERIAL_BEGIN traceId={} pqc={} rowCount={}", traceId, pqc, list.size());
        try {
            fillFeedbackMaterialDetails(list);
        } catch (RuntimeException exception) {
            log.error("pqc_submission_list stage=MATERIAL_FAILURE traceId={} pqc={} elapsedMs={} exceptionType={}", traceId,
                    pqc, elapsedMs(stageStartedAt), exception.getClass().getName());
            throw exception;
        }
        log.info("pqc_submission_list stage=MATERIAL_END traceId={} pqc={} elapsedMs={} rowCount={}", traceId, pqc,
                elapsedMs(stageStartedAt), list.size());
        if (MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(reqVO.getEventType())) {
            // Inspection events never allocate production reports; keep the list contract without a table read.
            list.forEach(row -> row.setReportAllocations(List.of()));
        } else {
            fillReportAllocations(list);
        }
        stageStartedAt = System.nanoTime();
        log.info("pqc_submission_list stage=QUANTITY_BEGIN traceId={} pqc={} rowCount={}", traceId, pqc, list.size());
        try {
            fillProductionOrderQuantities(list);
        } catch (RuntimeException exception) {
            log.error("pqc_submission_list stage=QUANTITY_FAILURE traceId={} pqc={} elapsedMs={} exceptionType={}", traceId,
                    pqc, elapsedMs(stageStartedAt), exception.getClass().getName());
            throw exception;
        }
        log.info("pqc_submission_list stage=QUANTITY_END traceId={} pqc={} elapsedMs={} rowCount={}", traceId, pqc,
                elapsedMs(stageStartedAt), list.size());
        log.info("pqc_submission_list stage=REQUEST_END traceId={} pqc={} elapsedMs={} rowCount={} total={}", traceId,
                pqc, elapsedMs(totalStartedAt), list.size(), total);
        return new PageResult<>(list, total);
    }

    private long countTimeline(ProcessPoolTimelinePageReqVO reqVO, Wrapper<?> filters, String traceId, boolean pqc) {
        long stageStartedAt = System.nanoTime();
        log.info("pqc_submission_list stage=COUNT_BEGIN traceId={} pqc={}", traceId, pqc);
        try {
            long total = timelineReadMapper.selectTimelineCount(reqVO, filters);
            log.info("pqc_submission_list stage=COUNT_END traceId={} pqc={} elapsedMs={} total={}", traceId, pqc,
                    elapsedMs(stageStartedAt), total);
            return total;
        } catch (RuntimeException exception) {
            log.error("pqc_submission_list stage=COUNT_FAILURE traceId={} pqc={} elapsedMs={} exceptionType={}", traceId,
                    pqc, elapsedMs(stageStartedAt), exception.getClass().getName());
            throw exception;
        }
    }

    private static long elapsedMs(long startedAt) {
        return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    @Override
    public ProcessPoolTimelineDetailRespVO getTimelineDetail(Long eventId) {
        if (eventId == null) {
            throw new IllegalArgumentException("工序池提交事件编号不能为空");
        }
        ProcessPoolTimelineEventReadDO event = timelineReadMapper.selectTimelineDetailById(eventId);
        if (event == null) {
            throw new IllegalArgumentException("工序池提交事件不存在，eventId=" + eventId);
        }
        ProcessPoolTimelineDetailRespVO detail = toDetailRespVO(event);
        fillSignatures(List.of(detail));
        fillFeedbackMaterialDetails(List.of(detail));
        fillReportAllocations(List.of(detail));
        fillProductionOrderQuantities(List.of(detail));
        return detail;
    }

    private void fillSignatures(List<? extends ProcessPoolTimelineEventRespVO> events) {
        List<Long> eventIds = events.stream().flatMap(event -> signatureEventIds(event).stream()).distinct().toList();
        if (eventIds.isEmpty()) return;
        Map<Long, List<ProcessPoolTimelineSignatureReadDO>> signaturesByEvent = timelineReadMapper
                .selectSignaturesByEventIds(eventIds).stream()
                .collect(Collectors.groupingBy(ProcessPoolTimelineSignatureReadDO::getEventId,
                        LinkedHashMap::new, Collectors.toList()));
        for (ProcessPoolTimelineEventRespVO event : events) {
            List<ProcessPoolTimelineSignatureReadDO> signatures = signatureEventIds(event).stream()
                    .flatMap(id -> signaturesByEvent.getOrDefault(id, List.of()).stream()).toList();
            event.setSubmissionSignatures(signatureLinks(signatures, "SUBMISSION"));
            event.setReviewSignatures(signatureLinks(signatures, "REVIEW"));
        }
    }

    private static List<Long> signatureEventIds(ProcessPoolTimelineEventRespVO event) {
        return event.getGroupedEventIds() == null || event.getGroupedEventIds().isEmpty()
                ? List.of(event.getId()) : event.getGroupedEventIds();
    }

    private static List<ProcessPoolTimelineEventRespVO.SignatureRespVO> signatureLinks(
            List<ProcessPoolTimelineSignatureReadDO> signatures, String type) {
        Map<Long, ProcessPoolTimelineEventRespVO.SignatureRespVO> links = new LinkedHashMap<>();
        signatures.stream().filter(signature -> type.equals(signature.getSignatureType())).forEach(signature ->
                links.putIfAbsent(signature.getSignatureId(), new ProcessPoolTimelineEventRespVO.SignatureRespVO()
                        .setSignatureId(signature.getSignatureId()).setSignerName(signature.getSignerName())
                        .setSignedAt(signature.getSignedAt()).setCompletedAt(signature.getCompletedAt())));
        return List.copyOf(links.values());
    }

    private void fillProductionOrderQuantities(List<? extends ProcessPoolTimelineEventRespVO> events) {
        Map<Long, ProcessPoolTimelineEventRespVO> productionRows = events.stream()
                .filter(row -> row.getReportManagementStatus() != null)
                .collect(Collectors.toMap(ProcessPoolTimelineEventRespVO::getId, Function.identity()));
        if (productionRows.isEmpty()) return;
        for (ProcessPoolTimelineEventReadDO quantities : timelineReadMapper
                .selectProductionOrderQuantitiesByEventIds(new ArrayList<>(productionRows.keySet()))) {
            productionRows.get(quantities.getId())
                    .setWorkOrderQuantity(quantities.getWorkOrderQuantity())
                    .setProcessReportedQuantity(quantities.getProcessReportedQuantity());
        }
    }

    private void prepareSubmitDateWindow(ProcessPoolTimelinePageReqVO reqVO) {
        if (reqVO == null) {
            throw new IllegalArgumentException(PAGE_REQUEST_REQUIRED_MESSAGE);
        }
        if (reqVO.getSubmitDate() == null) {
            reqVO.setSubmittedAtStart(null).setSubmittedAtEnd(null);
            return;
        }
        reqVO.setSubmittedAtStart(reqVO.getSubmitDate().atStartOfDay())
                .setSubmittedAtEnd(reqVO.getSubmitDate().plusDays(1).atStartOfDay());
    }

    private ProcessPoolTimelineEventRespVO toEventRespVO(ProcessPoolTimelineEventReadDO event) {
        ProcessPoolTimelineEventRespVO respVO = new ProcessPoolTimelineEventRespVO();
        copyEventFields(event, respVO);
        return respVO;
    }

    private ProcessPoolTimelineDetailRespVO toDetailRespVO(ProcessPoolTimelineEventReadDO event) {
        ProcessPoolTimelineDetailRespVO respVO = new ProcessPoolTimelineDetailRespVO();
        copyEventFields(event, respVO);
        respVO.setReadonlyActions(new ProcessPoolTimelineDetailRespVO.ReadonlyActions()
                .setCanModifyOriginalRecord(false)
                .setCanGenerateAuditCopy(false)
                .setCanExecuteFifoAllocation(false));
        return respVO;
    }

    private void copyEventFields(ProcessPoolTimelineEventReadDO event, ProcessPoolTimelineEventRespVO respVO) {
        respVO.setId(event.getId())
                .setProcessPoolId(event.getProcessPoolId())
                .setSubmittedAt(event.getSubmittedAt())
                .setInitialSubmittedAt(event.getInitialSubmittedAt())
                .setLoginUserId(event.getLoginUserId())
                .setLoginUserName(event.getLoginUserName())
                .setActualEmployeeUserId(event.getActualEmployeeUserId())
                .setActualEmployeeUserName(event.getActualEmployeeUserName())
                .setSignatureEmployeeUserId(event.getSignatureEmployeeUserId())
                .setSignatureEmployeeUserName(event.getSignatureEmployeeUserName())
                .setElectronicSignatureId(event.getElectronicSignatureId())
                .setDeviceId(event.getDeviceId())
                .setDeviceCode(event.getDeviceCode())
                .setDeviceName(event.getDeviceName())
                .setWorkstationId(event.getWorkstationId())
                .setWorkstationCode(event.getWorkstationCode())
                .setWorkstationName(event.getWorkstationName())
                .setRouteId(event.getRouteId())
                .setRouteCode(event.getRouteCode())
                .setRouteProcessId(event.getRouteProcessId())
                .setProcessId(event.getProcessId())
                .setProcessCode(resolveDisplayProcessCode(event))
                .setProcessName(resolveDisplayProcessName(event))
                .setTemplateType(event.getTemplateType())
                .setTemplateTypeName(event.getTemplateTypeName())
                .setWorkOrderId(event.getWorkOrderId())
                .setWorkOrderCode(event.getWorkOrderCode())
                .setWorkOrderName(event.getWorkOrderName())
                .setNonconformanceReviewPending(event.getNonconformanceReviewPending())
                .setTemporaryFrozen(event.getTemporaryFrozen())
                .setProductId(event.getProductId())
                .setProductCode(event.getProductCode())
                .setProductName(event.getProductName())
                .setActiveOrderId(event.getActiveOrderId())
                .setBatchExecutionId(event.getBatchExecutionId())
                .setReleased(Boolean.TRUE.equals(event.getReleased()))
                .setProductionReportLocked(event.getProductionReportLocked())
                .setPqcTaskId(event.getPqcTaskId())
                .setInspectionType(event.getInspectionType())
                .setPqcBusinessDate(event.getPqcBusinessDate())
                .setPqcShiftCode(event.getPqcShiftCode())
                .setRoundNo(event.getRoundNo())
                .setPqcSubmissionGroupId(event.getPqcSubmissionGroupId())
                .setGroupedEventIds(event.getGroupedEventIds())
                .setGroupedOriginalPayloadJsons(event.getGroupedOriginalPayloadJsons())
                .setSourceFeedbackId(event.getSourceFeedbackId())
                .setSourceRecordbookEntryId(event.getSourceRecordbookEntryId())
                .setSourceRecordbookEventId(event.getSourceRecordbookEventId())
                .setOutputQuantity(event.getReportOutputQuantity())
                .setReportAllocatedQuantity(event.getReportAllocatedQuantity())
                .setReportUnallocatedQuantity(event.getReportUnallocatedQuantity())
                .setReportManagementStatus(event.getReportManagementStatus())
                .setReportReleaseStatus(event.getReportReleaseStatus())
                .setSubmittedSummary(event.getSubmittedSummary())
                .setOriginalPayloadJson(event.getOriginalPayloadJson())
                .setDisplayedRevisionId(event.getDisplayedRevisionId())
                .setDisplayedReviewId(event.getDisplayedReviewId())
                .setDisplayedReviewRound(event.getDisplayedReviewRound())
                .setPqcResult(event.getPqcResult())
                .setPqcSummary(event.getPqcSummary())
                .setProcessInspectionAggregationStatus(event.getProcessInspectionAggregationStatus())
                .setProcessInspectionReviewId(event.getProcessInspectionReviewId())
                .setProcessInspectionAggregatedAt(event.getProcessInspectionAggregatedAt())
                .setFifoAllocationStatus(event.getFifoAllocationStatus())
                .setFifoAllocationSummary(event.getFifoAllocationSummary())
                .setAuditCopyStatus(event.getAuditCopyStatus())
                .setAuditCopySummary(event.getAuditCopySummary())
                .setSubmissionReviewStatus(event.getSubmissionReviewStatus())
                .setSubmissionReviewRemark(event.getSubmissionReviewRemark())
                .setSubmissionReviewLeaderUserId(event.getSubmissionReviewLeaderUserId())
                .setSubmissionReviewLeaderUserName(event.getSubmissionReviewLeaderUserName())
                .setSubmissionReviewedAt(event.getSubmissionReviewedAt())
                .setModificationHistorySummary(event.getModificationHistorySummary());
        if (MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())
                || MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())) {
            var displayedContext = MesSubmissionReviewExpectedContext.fromDisplayedEvent(event);
            if (MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())
                    && !"APPROVED".equals(event.getDisplayedReviewStatus())
                    && cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesInternalProductionReview
                        .isLastStep(event.getOriginalPayloadJson())) {
                var scope = internalReview.displayed(event.getId(), event.getOriginalPayloadJson());
                displayedContext.setInternalReviewHash(scope.hash(event.getId()));
                respVO.setInternalReviewItems(scope.items());
            }
            respVO.setDisplayedPayloadHash(MesCorrectionBaselineGuard.payloadHash(event.getOriginalPayloadJson()));
            respVO.setExpectedReviews(List.of(displayedContext));
            respVO.setDisplayedReviewEvidence("REJECTED".equals(event.getDisplayedReviewStatus()) ? reviewEvidenceReader.read(event) : List.of());
        }
        fillProductionSubmissionPayload(event, respVO);
    }

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService pqcReviewHandoffService;

    private List<ProcessPoolTimelineEventRespVO> enrichPqcSubmissionGroupRows(ProcessPoolTimelinePageReqVO reqVO,
                                                                              List<ProcessPoolTimelineEventRespVO> list) {
        if (list.isEmpty() || reqVO == null
                || !MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(reqVO.getEventType())) {
            return list;
        }
        List<String> groupIds = list.stream()
                .map(ProcessPoolTimelineEventRespVO::getPqcSubmissionGroupId)
                .filter(StrUtil::isNotBlank)
                .map(String::trim)
                .distinct()
                .toList();
        Map<String, List<ProcessPoolTimelineEventReadDO>> eventPayloadsByGroupId = groupIds.isEmpty()
                ? Map.of()
                : timelineReadMapper.selectPqcSubmissionGroupPayloadsByGroupIds(
                        groupIds, "CURRENT".equals(reqVO.getPqcFormView())).stream()
                .filter(row -> StrUtil.isNotBlank(row.getPqcSubmissionGroupId()))
                .collect(Collectors.groupingBy(row -> row.getPqcSubmissionGroupId().trim(),
                        LinkedHashMap::new, Collectors.toList()));
        List<ProcessPoolTimelineEventRespVO> enrichedRows = new ArrayList<>();
        for (ProcessPoolTimelineEventRespVO row : list) {
            PqcSubmissionRowAccumulator accumulator = new PqcSubmissionRowAccumulator(row);
            List<ProcessPoolTimelineEventReadDO> groupedPayloads = StrUtil.isBlank(row.getPqcSubmissionGroupId())
                    ? List.of()
                    : eventPayloadsByGroupId.getOrDefault(row.getPqcSubmissionGroupId().trim(), List.of());
            if (reqVO.getEventIds() != null && (groupedPayloads.stream()
                    .anyMatch(member -> !reqVO.getEventIds().contains(member.getId()))
                    || (StrUtil.isNotBlank(row.getPqcSubmissionGroupId()) && groupedPayloads.stream()
                    .noneMatch(member -> Objects.equals(row.getId(), member.getId()))))) {
                throw exception(PRO_PROCESS_POOL_TEAM_TARGET_SCOPE_DENIED, "PQC复核组");
            }
            if (!groupedPayloads.isEmpty()) {
                row.setExpectedReviews(groupedPayloads.stream().map(MesSubmissionReviewExpectedContext::fromDisplayedEvent).toList());
                row.setDisplayedReviewEvidence(groupedPayloads.stream().flatMap(member -> ("REJECTED".equals(member.getDisplayedReviewStatus()) ? reviewEvidenceReader.read(member) : List.<TimelineReviewEvidenceReader.Evidence>of()).stream()).toList());
            }
            if (groupedPayloads.isEmpty()) {
                accumulator.add(row.getId(), row.getOriginalPayloadJson());
            } else {
                groupedPayloads.forEach(groupedPayload ->
                        accumulator.add(groupedPayload.getId(), groupedPayload.getOriginalPayloadJson()));
            }
            enrichedRows.add(accumulator.toRow());
        }
        return enrichedRows;
    }

    private class PqcSubmissionRowAccumulator {
        private final ProcessPoolTimelineEventRespVO representative;
        private final List<Long> eventIds = new ArrayList<>();
        private final List<String> payloadJsons = new ArrayList<>();
        private final List<Map<String, Object>> payloads = new ArrayList<>();
        private final Map<String, Object> itemDetailByKey = new LinkedHashMap<>();
        private final Map<String, Object> itemResultByKey = new LinkedHashMap<>();

        private PqcSubmissionRowAccumulator(ProcessPoolTimelineEventRespVO representative) {
            this.representative = representative;
        }

        private void add(Long eventId, String originalPayloadJson) {
            if (eventId == null) {
                throw new IllegalStateException("PQC提交分组缺少来源事件编号，不能合并显示");
            }
            eventIds.add(eventId);
            if (StrUtil.isNotBlank(originalPayloadJson)) {
                payloadJsons.add(originalPayloadJson);
                Map<String, Object> payload = parseOriginalPayload(originalPayloadJson);
                if (payload != null) {
                    payloads.add(payload);
                    appendPqcItems(itemDetailByKey, payload.get("pqcItemDetails"));
                    appendPqcItems(itemResultByKey, payload.get("itemResults"));
                }
            }
        }

        private ProcessPoolTimelineEventRespVO toRow() {
            representative.setGroupedEventIds(List.copyOf(eventIds));
            if (eventIds.size() <= 1 || payloads.isEmpty()) {
                // A single event already carries its exact snapshot in originalPayloadJson.
                return representative;
            }
            representative.setGroupedOriginalPayloadJsons(List.copyOf(payloadJsons));
            representative.setOriginalPayloadJson(buildGroupedPqcPayloadJson());
            return representative;
        }

        private String buildGroupedPqcPayloadJson() {
            Map<String, Object> groupedPayload = new LinkedHashMap<>(payloads.get(0));
            groupedPayload.put("groupedEventIds", List.copyOf(eventIds));
            // Exact member snapshots are sent once in the response's groupedOriginalPayloadJsons.
            groupedPayload.put("pqcItemDetails", new ArrayList<>(itemDetailByKey.values()));
            groupedPayload.put("itemResults", new ArrayList<>(itemResultByKey.values()));
            groupedPayload.put("actualInspectionQuantity", resolveGroupedQuantity("actualInspectionQuantity"));
            groupedPayload.put("scrapQuantity", resolveGroupedQuantity("scrapQuantity"));
            return JsonUtils.toJsonString(groupedPayload);
        }

        private String resolveGroupedQuantity(String key) {
            List<String> values = payloads.stream()
                    .map(payload -> payload.get(key))
                    .filter(Objects::nonNull)
                    .map(value -> String.valueOf(value).trim())
                    .filter(StrUtil::isNotBlank)
                    .distinct()
                    .toList();
            if (values.isEmpty()) {
                return null;
            }
            return String.join("、", values);
        }

        private void appendPqcItems(Map<String, Object> target, Object source) {
            if (!(source instanceof List<?> items)) {
                return;
            }
            for (int index = 0; index < items.size(); index++) {
                Object item = items.get(index);
                if (!(item instanceof Map<?, ?> rawItem)) {
                    continue;
                }
                Object rawKey = rawItem.get("itemCode");
                String key = rawKey == null ? "item-" + index : String.valueOf(rawKey).trim();
                if (StrUtil.isBlank(key)) {
                    key = "item-" + index;
                }
                if (!target.containsKey(key)) {
                    target.put(key, item);
                }
            }
        }
    }

    private void fillProductionSubmissionPayload(ProcessPoolTimelineEventReadDO event,
                                                 ProcessPoolTimelineEventRespVO respVO) {
        Map<String, Object> payload = parseOriginalPayload(event.getOriginalPayloadJson());
        if (payload == null || payload.isEmpty()) {
            return;
        }
        if (!MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())) {
            respVO.setOutputQuantity(toBigDecimal(payload.get("outputQuantity")));
        }
        respVO.setLossQuantity(toBigDecimal(payload.get("lossQuantity")))
                .setLossDetails(convertValue(payload.get("lossDetails"), LOSS_DETAIL_TYPE))
                .setMaterialDetails(convertValue(payload.get("materialDetails"), MATERIAL_DETAIL_TYPE))
                .setSelectedDevice(convertValue(payload.get("selectedDevice"),
                        ProcessPoolTimelineEventRespVO.SelectedDeviceRespVO.class))
                .setSelectedDevices(toSelectedDevices(payload.get("selectedDevices")))
                .setDeviceParameterReadings(convertValue(payload.get("deviceParameterReadings"),
                        DEVICE_PARAMETER_READING_TYPE));
    }

    private void fillFeedbackMaterialDetails(List<? extends ProcessPoolTimelineEventRespVO> events) {
        if (events.isEmpty()) {
            return;
        }
        Map<Long, ProcessPoolTimelineEventRespVO> eventByFeedbackId = events.stream()
                .filter(event -> event.getSourceFeedbackId() != null)
                .collect(Collectors.toMap(ProcessPoolTimelineEventRespVO::getSourceFeedbackId,
                        Function.identity(), (a, b) -> a, LinkedHashMap::new));
        if (eventByFeedbackId.isEmpty()) {
            return;
        }
        Map<Long, List<MesProFeedbackMaterialDO>> materialByFeedbackId =
                timelineReadMapper.selectFeedbackMaterialsByFeedbackIds(List.copyOf(eventByFeedbackId.keySet()))
                        .stream()
                        .collect(Collectors.groupingBy(MesProFeedbackMaterialDO::getFeedbackId,
                                LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<Long, ProcessPoolTimelineEventRespVO> entry : eventByFeedbackId.entrySet()) {
            List<MesProFeedbackMaterialDO> materials = materialByFeedbackId.getOrDefault(entry.getKey(), List.of());
            if (!materials.isEmpty()) {
                entry.getValue().setMaterialDetails(mergeFeedbackMaterialDetails(
                        entry.getValue().getMaterialDetails(), materials));
            }
        }
    }

    private List<ProcessPoolTimelineEventRespVO.MaterialDetailRespVO> mergeFeedbackMaterialDetails(
            List<ProcessPoolTimelineEventRespVO.MaterialDetailRespVO> payloadMaterials,
            List<MesProFeedbackMaterialDO> feedbackMaterials) {
        Map<Long, ProcessPoolTimelineEventRespVO.MaterialDetailRespVO> payloadByMaterialId =
                payloadMaterials == null ? Map.of() : payloadMaterials.stream()
                        .filter(material -> material.getMaterialId() != null)
                        .collect(Collectors.toMap(ProcessPoolTimelineEventRespVO.MaterialDetailRespVO::getMaterialId,
                                Function.identity(), (a, b) -> a, LinkedHashMap::new));
        return feedbackMaterials.stream()
                .map(material -> mergeFeedbackMaterialDetail(payloadByMaterialId.get(material.getMaterialId()),
                        material))
                .toList();
    }

    private ProcessPoolTimelineEventRespVO.MaterialDetailRespVO mergeFeedbackMaterialDetail(
            ProcessPoolTimelineEventRespVO.MaterialDetailRespVO payload,
            MesProFeedbackMaterialDO material) {
        ProcessPoolTimelineEventRespVO.MaterialDetailRespVO result =
                payload == null ? new ProcessPoolTimelineEventRespVO.MaterialDetailRespVO() : payload;
        result.setMaterialId(material.getMaterialId())
                .setMaterialCode(StrUtil.blankToDefault(result.getMaterialCode(), material.getMaterialCode()))
                .setMaterialName(StrUtil.blankToDefault(result.getMaterialName(), material.getMaterialName()))
                .setOutputQuantity(result.getOutputQuantity() == null
                        ? material.getOutputQuantity() : result.getOutputQuantity())
                .setLossQuantity(result.getLossQuantity() == null
                        ? material.getLossQuantity() : result.getLossQuantity());
        if (result.getLossDetails() == null || result.getLossDetails().isEmpty()) {
            result.setLossDetails(convertJson(material.getLossDetailsJson(), LOSS_DETAIL_TYPE));
        }
        if ((result.getSelectedDevices() == null || result.getSelectedDevices().isEmpty())
                && StrUtil.isNotBlank(material.getSelectedDeviceJson())) {
            result.setSelectedDevices(convertSelectedDevicesJson(material.getSelectedDeviceJson()));
        }
        if (result.getDeviceParameterReadings() == null || result.getDeviceParameterReadings().isEmpty()) {
            result.setDeviceParameterReadings(convertJson(material.getDeviceParameterReadingsJson(),
                    DEVICE_PARAMETER_READING_TYPE));
        }
        return result;
    }

    private <T> T convertJson(String json, TypeReference<T> typeReference) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        return JsonUtils.parseObject(json, typeReference);
    }

    private List<ProcessPoolTimelineEventRespVO.SelectedDeviceRespVO> convertSelectedDevicesJson(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        String trimmed = json.trim();
        if (trimmed.startsWith("[")) {
            return JsonUtils.parseObject(trimmed, SELECTED_DEVICE_LIST_TYPE);
        }
        if (trimmed.startsWith("{")) {
            ProcessPoolTimelineEventRespVO.SelectedDeviceRespVO device = JsonUtils.parseObject(trimmed,
                    ProcessPoolTimelineEventRespVO.SelectedDeviceRespVO.class);
            return device == null ? null : List.of(device);
        }
        throw new IllegalArgumentException("selectedDeviceJson 快照格式无效，必须是数组或单设备对象");
    }

    private Map<String, Object> parseOriginalPayload(String originalPayloadJson) {
        return JsonUtils.parseObject(originalPayloadJson, PAYLOAD_TYPE);
    }

    private void fillReportAllocations(List<? extends ProcessPoolTimelineEventRespVO> events) {
        if (events.isEmpty()) {
            return;
        }
        Map<Long, ProcessPoolTimelineEventRespVO> eventById = events.stream().collect(Collectors.toMap(
                ProcessPoolTimelineEventRespVO::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        Map<Long, List<ProcessPoolTimelineReportAllocationReadDO>> allocationsByEvent =
                timelineReadMapper.selectReportAllocationsByEventIds(List.copyOf(eventById.keySet())).stream()
                        .collect(Collectors.groupingBy(ProcessPoolTimelineReportAllocationReadDO::getEventId,
                                LinkedHashMap::new, Collectors.toList()));
        for (ProcessPoolTimelineEventRespVO event : events) {
            List<ProcessPoolTimelineReportAllocationReadDO> allocations =
                    allocationsByEvent.getOrDefault(event.getId(), List.of());
            List<ProcessPoolTimelineEventRespVO.ReportAllocationRespVO> lines = allocations.stream()
                    .map(line -> new ProcessPoolTimelineEventRespVO.ReportAllocationRespVO()
                            .setAllocationId(line.getAllocationId())
                            .setActiveOrderId(line.getActiveOrderId())
                            .setWorkOrderId(line.getWorkOrderId())
                            .setWorkOrderCode(line.getWorkOrderCode())
                            .setAllocatedQuantity(line.getAllocatedQuantity())
                            .setOverageQuantity(requireAllocationOverage(line))
                            .setNeedsAdjustment(Boolean.TRUE.equals(line.getNeedsAdjustment()))
                            .setReleased(Boolean.TRUE.equals(line.getReleased()))
                            .setEditable(!Boolean.TRUE.equals(line.getReleased())))
                    .toList();
            event.setReportAllocations(lines);
        }
    }

    private static BigDecimal requireAllocationOverage(ProcessPoolTimelineReportAllocationReadDO line) {
        if (line.getOverageQuantity() == null || line.getNeedsAdjustment() == null) {
            throw new IllegalStateException("Missing formal order-process overage for report allocation "
                    + line.getAllocationId());
        }
        return line.getOverageQuantity();
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        if (value instanceof BigDecimal bigDecimal) {
            return bigDecimal;
        }
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        return new BigDecimal(String.valueOf(value).trim());
    }

    private static <T> T convertValue(Object value, Class<T> targetClass) {
        return value == null ? null : JsonUtils.getObjectMapper().convertValue(value, targetClass);
    }

    private static <T> T convertValue(Object value, TypeReference<T> typeReference) {
        return value == null ? null : JsonUtils.getObjectMapper().convertValue(value, typeReference);
    }

    private static List<ProcessPoolTimelineEventRespVO.SelectedDeviceRespVO> toSelectedDevices(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof List<?>) {
            return convertValue(value, SELECTED_DEVICE_LIST_TYPE);
        }
        if (value instanceof Map<?, ?>) {
            return List.of(convertValue(value, ProcessPoolTimelineEventRespVO.SelectedDeviceRespVO.class));
        }
        throw new IllegalArgumentException("selectedDevices 快照格式无效，必须是数组或单设备对象");
    }

    private static String resolveDisplayProcessCode(ProcessPoolTimelineEventReadDO event) {
        if (event == null) {
            return null;
        }
        if (StrUtil.isNotBlank(event.getProcessCode())) {
            return event.getProcessCode();
        }
        if (MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())) {
            return event.getQaProcessCode();
        }
        return event.getProcessCode();
    }

    private static String resolveDisplayProcessName(ProcessPoolTimelineEventReadDO event) {
        if (event == null) {
            return null;
        }
        if (StrUtil.isNotBlank(event.getProcessName())) {
            return event.getProcessName();
        }
        if (MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())) {
            return MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON.equals(event.getQaRegulationOwnerModule())
                    ? QaProcessDisplayName.forCommonRegulation(event.getQaProcessName()) : event.getQaProcessName();
        }
        return event.getProcessName();
    }

}
