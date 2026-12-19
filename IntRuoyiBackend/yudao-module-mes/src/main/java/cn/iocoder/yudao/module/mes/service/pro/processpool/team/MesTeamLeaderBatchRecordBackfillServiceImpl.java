package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProBatchRecordExecutionOpenOrCreateByContextReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProBatchRecordExecutionOpenOrCreateByContextRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordCellLinkRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteFlowProcessBatchRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordCellLinkRuleMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteFlowProcessBatchRecordMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditChange;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditHasher;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSaveChangesCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSaveResult;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditValueType;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrCompletionSourceBackfillService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordcelllink.MesProductionPickListSourceService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordcelllink.MesProductionPickListSourceServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.DecimalNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_BATCH_RECORD_BINDING_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_BATCH_RECORD_EXECUTION_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_BATCH_RECORD_FIELD_MAPPING_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED;

@Service
public class MesTeamLeaderBatchRecordBackfillServiceImpl implements MesTeamLeaderBatchRecordBackfillService {

    static final String USE_TYPE_BATCH = "BATCH";
    static final String RECORD_CATEGORY_BATCH_RECORD = "BATCH_RECORD";
    static final String FORM_SLOT_TYPE_PROCESS_INSPECTION = "PROCESS_INSPECTION";
    static final String FORM_SLOT_TYPE_LOSS_REPORT = "LOSS_REPORT";
    static final String SCOPE_TYPE_ROUTE_VERSION = "ROUTE_VERSION";
    static final String SOURCE_TYPE_PROCESS_POOL_REPORT = "PROCESS_POOL_REPORT";
    static final String SOURCE_TYPE_PRODUCTION_PICK_LIST = MesProductionPickListSourceService.SOURCE_TYPE;
    private static final String PROCESS_POOL_DEVICE_SCOPE_SEPARATOR = "@device:";
    private static final String PROCESS_POOL_DEVICE_GROUP_SCOPE_SEPARATOR = "@deviceGroup:";
    private static final int FIELD_AUDIT_IDEMPOTENCY_KEY_LENGTH = 64;

    private final MesProRouteFlowProcessBatchRecordMapper bindingMapper;
    private final MesProBatchRecordExecutionService executionService;
    private final MesProBatchRecordExecutionMapper executionMapper;
    private final MesProBatchRecordCellLinkRuleMapper ruleMapper;
    private final MesProBatchRecordExecutionFieldAuditService fieldAuditService;
    private final MesProductionPickListSourceService productionPickListSourceService;

    public MesTeamLeaderBatchRecordBackfillServiceImpl(MesProRouteFlowProcessBatchRecordMapper bindingMapper,
                                                       MesProBatchRecordExecutionService executionService,
                                                       MesProBatchRecordExecutionMapper executionMapper,
                                                       MesProBatchRecordCellLinkRuleMapper ruleMapper,
                                                       MesProBatchRecordExecutionFieldAuditService fieldAuditService,
                                                       MesProductionPickListSourceService productionPickListSourceService) {
        this.bindingMapper = bindingMapper;
        this.executionService = executionService;
        this.executionMapper = executionMapper;
        this.ruleMapper = ruleMapper;
        this.fieldAuditService = fieldAuditService;
        this.productionPickListSourceService = productionPickListSourceService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesTeamLeaderBatchRecordBackfillResult backfillCompletedProcess(
            MesTeamLeaderBatchRecordBackfillCommand command) {
        validate(command);
        MesProProcessPoolEventDO event = command.getEvent();
        MesProWorkOrderDO workOrder = command.getWorkOrder();
        MesProcessPoolReportAllocationDO allocation = command.getAllocation();
        List<MesProProcessPoolEventDO> sourceEvents = sourceEvents(command);
        List<MesProcessPoolReportAllocationDO> allocations = allocations(command);
        List<MesProcessPoolSubmissionReviewDO> reviews = reviews(command);
        validateSources(event, allocation, sourceEvents, allocations);
        MesProRouteFlowProcessBatchRecordDO binding = requireFormalBinding(command);
        List<MesProBatchRecordCellLinkRuleDO> rules = command.getMappingRules() == null
                ? ruleMapper.selectEnabledListByScopeAndTargetReport(
                        SCOPE_TYPE_ROUTE_VERSION, binding.getBatchRecordVersionId(), binding.getBatchRecordReportId())
                : List.copyOf(command.getMappingRules());
        if (rules.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_FIELD_MAPPING_REQUIRED,
                    allocation.getRouteProcessId(), binding.getBatchRecordReportId(), "*");
        }
        List<MesProBatchRecordCellLinkRuleDO> writableRules = rules;
        if (command.getPickListBindingId() == null && rules.stream().anyMatch(this::isPickListRule)) {
            var receipt = command.getCompletionReceipt();
            if (!MesTeamLeaderBatchRecordBackfillCommand.hasMissingPickList(receipt)
                    || !Objects.equals(receipt.getActiveOrderId(), allocation.getActiveOrderId())
                    || !Objects.equals(receipt.getWorkOrderId(), workOrder.getId())
                    || !Objects.equals(receipt.getRouteId(), binding.getRouteId())) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "batchRecordBackfill.pickListBindingId");
            }
            // Keep the complete mapping for identity and target checks; omit only unavailable values.
            rules.stream().filter(this::isPickListRule).forEach(rule ->
                    MesProductionPickListSourceServiceImpl.validateSourceFieldCode(rule.getSourceFieldCode()));
            writableRules = rules.stream().filter(rule -> !isPickListRule(rule)).toList();
        }
        Map<String, MesProductionPickListSourceService.ResolvedValue> pickListValues =
                resolvePickListValues(command, workOrder, binding, writableRules);
        String aggregateHash = aggregateHash(command, sourceEvents, allocations);
        String idempotencyKey = idempotencyKey(command, event, allocation, aggregateHash, pickListValues);

        // Only the frozen-source adapter supplies this internal, empty-target command contract.
        // Audit text is its evidence label, not the selector of this system opening path.
        boolean frozenCompletionSource = command.isRequireEmptyTargets();
        if (frozenCompletionSource && (command.getBatchExecutionId() == null
                || command.getBatchExecutionTaskId() == null || command.getRouteBinding() == null
                || command.getMappingRules() == null || command.getAggregateHash() == null
                || !command.getAggregateHash().matches("[a-f0-9]{64}")
                || command.getIdempotencyKey() == null || command.getSourceAuditReasonText() == null
                || !command.getSourceAuditReasonText().startsWith(MesProEdhrCompletionSourceBackfillService.AUDIT_REASON_PREFIX))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "completionSourceBackfill");
        }
        MesProBatchRecordExecutionOpenOrCreateByContextRespVO opened = frozenCompletionSource
                        ? executionService.openOrCreateForCompletionSource(toOpenReq(command, workOrder, binding))
                        : executionService.openOrCreateByContext(toOpenReq(command, workOrder, binding));
        if (opened == null || opened.getId() == null) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_EXECUTION_REQUIRED, binding.getBatchRecordReportId());
        }
        MesProBatchRecordExecutionDO execution = executionMapper.selectById(opened.getId());
        if (execution == null) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_EXECUTION_REQUIRED, binding.getBatchRecordReportId());
        }
        validateExecutionContext(command, workOrder, binding, execution);
        Map<String, SnapshotField> fields = snapshotFields(execution.getExecutionSnapshotJson());
        Map<String, JsonNode> currentValues = currentValues(execution.getCellValuesJson());
        if (writableRules.size() != rules.size()) {
            for (var rule : rules) {
                if (isPickListRule(rule)) {
                    valueType(rule, requireTargetField(binding, rule, fields));
                }
            }
        }
        if (command.isRequireEmptyTargets()) {
            for (MesProBatchRecordCellLinkRuleDO rule : writableRules) {
                JsonNode current = currentValues.get(cellKey(rule.getTargetRowIndex(), rule.getTargetColumnIndex()));
                if (current != null && !current.isNull() && !current.isMissingNode()
                        && !(current.isTextual() && current.textValue().isBlank())) {
                    throw exception(PRO_PROCESS_POOL_BATCH_RECORD_FIELD_MAPPING_REQUIRED,
                            binding.getRouteProcessId(), binding.getBatchRecordReportId(),
                            "目标单元格已有填写值，禁止自动覆盖：" + rule.getTargetCellKey());
                }
            }
        }
        Map<Long, MesProProcessPoolEventDO> sourceEventMap = sourceEventMap(sourceEvents);
        Map<Long, MesProcessPoolSubmissionReviewDO> reviewMap = reviewMap(reviews);
        if (writableRules.isEmpty()) {
            return new MesTeamLeaderBatchRecordBackfillResult().setExecutionId(execution.getId()).setAppliedFieldCount(0);
        }
        Map<Long, JsonNode> payloadCache = new LinkedHashMap<>();
        List<MesProBatchRecordExecutionFieldAuditChange> changes = writableRules.stream()
                .map(rule -> toChange(event, allocations, binding, rule, fields, currentValues, sourceEventMap,
                        reviewMap, payloadCache, pickListValues))
                .toList();
        MesProBatchRecordExecutionFieldAuditSaveResult saveResult = fieldAuditService.saveSystemCellLinkChanges(
                new MesProBatchRecordExecutionFieldAuditSaveChangesCommand()
                        .setExecutionId(execution.getId())
                        .setIdempotencyKey(idempotencyKey)
                        .setBaseCellValuesHash(execution.getCellValuesHash())
                        .setBaseFieldAuditRevision(execution.getFieldAuditRevision())
                        .setBaseFieldAuditHeadHash(execution.getFieldAuditHeadHash())
                        .setReasonCategory("OTHER")
                        .setReasonText(command.getSourceAuditReasonText() == null
                                ? "生产组长确认报工后自动回填正式批记录" : command.getSourceAuditReasonText())
                        .setChanges(changes));
        return new MesTeamLeaderBatchRecordBackfillResult()
                .setExecutionId(execution.getId())
                .setAppliedFieldCount(saveResult == null || saveResult.getChangedFieldCount() == null
                        ? changes.size() : saveResult.getChangedFieldCount())
                .setAuditBatchId(saveResult == null ? null : saveResult.getAuditBatchId())
                .setCellValuesHash(saveResult == null ? null : saveResult.getCellValuesHash())
                .setFieldAuditHeadHash(saveResult == null ? null : saveResult.getFieldAuditHeadHash())
                .setIdempotencyKey(idempotencyKey);
    }

    private void validate(MesTeamLeaderBatchRecordBackfillCommand command) {
        if (command == null || command.getEvent() == null || command.getAllocation() == null
                || command.getWorkOrder() == null || command.getEvent().getId() == null
                || command.getEvent().getProcessId() == null
                || command.getAllocation().getId() == null || command.getAllocation().getWorkOrderId() == null
                || command.getAllocation().getRouteProcessId() == null
                || command.getAllocation().getProcessId() == null
                || command.getWorkOrder().getId() == null
                || (command.getBatchExecutionId() == null) != (command.getBatchExecutionTaskId() == null)
                || command.getBatchExecutionId() != null && command.getBatchExecutionId() <= 0
                || command.getBatchExecutionTaskId() != null && command.getBatchExecutionTaskId() <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "batchRecordBackfill");
        }
    }

    private List<MesProProcessPoolEventDO> sourceEvents(MesTeamLeaderBatchRecordBackfillCommand command) {
        if (command.getSourceEvents() == null || command.getSourceEvents().isEmpty()) {
            return List.of(command.getEvent());
        }
        return List.copyOf(command.getSourceEvents());
    }

    private List<MesProcessPoolReportAllocationDO> allocations(MesTeamLeaderBatchRecordBackfillCommand command) {
        if (command.getAllocations() == null || command.getAllocations().isEmpty()) {
            return List.of(command.getAllocation());
        }
        return List.copyOf(command.getAllocations());
    }

    private List<MesProcessPoolSubmissionReviewDO> reviews(MesTeamLeaderBatchRecordBackfillCommand command) {
        if (command.getReviews() == null || command.getReviews().isEmpty()) {
            return List.of();
        }
        return List.copyOf(command.getReviews());
    }

    private void validateSources(MesProProcessPoolEventDO event, MesProcessPoolReportAllocationDO allocation,
                                 List<MesProProcessPoolEventDO> sourceEvents,
                                 List<MesProcessPoolReportAllocationDO> allocations) {
        List<Long> sourceEventIds = sourceEvents.stream()
                .map(MesProProcessPoolEventDO::getId)
                .toList();
        List<Long> allocationIds = allocations.stream()
                .map(MesProcessPoolReportAllocationDO::getId)
                .toList();
        if (!Objects.equals(event.getProcessId(), allocation.getProcessId())
                || hasDuplicates(sourceEventIds)
                || hasDuplicates(allocationIds)
                || sourceEvents.stream().anyMatch(source -> source == null || source.getId() == null
                || !Objects.equals(allocation.getProcessId(), source.getProcessId()))
                || allocations.stream().anyMatch(sourceAllocation -> sourceAllocation == null
                || sourceAllocation.getId() == null || sourceAllocation.getEventId() == null
                || !sourceEventIds.contains(sourceAllocation.getEventId())
                || !Objects.equals(allocation.getWorkOrderId(), sourceAllocation.getWorkOrderId())
                || !Objects.equals(allocation.getRouteProcessId(), sourceAllocation.getRouteProcessId())
                || !Objects.equals(allocation.getProcessId(), sourceAllocation.getProcessId()))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "batchRecordBackfillSources");
        }
    }

    private static boolean hasDuplicates(List<Long> ids) {
        return ids.size() != new LinkedHashSet<>(ids).size();
    }

    private MesProRouteFlowProcessBatchRecordDO requireFormalBinding(MesTeamLeaderBatchRecordBackfillCommand command) {
        if (command.getRouteBinding() != null) {
            return requireVersionedFormalBinding(command);
        }
        return requireFormalBinding(command.getAllocation().getRouteProcessId());
    }

    private MesProRouteFlowProcessBatchRecordDO requireVersionedFormalBinding(
            MesTeamLeaderBatchRecordBackfillCommand command) {
        MesProRouteFlowProcessBatchRecordDO binding = command.getRouteBinding();
        MesProcessPoolReportAllocationDO allocation = command.getAllocation();
        MesProProcessPoolEventDO event = command.getEvent();
        var snapshot = command.getProcessSnapshot();
        if (snapshot != null && snapshot.getPublishedRouteProcessId() != null
                && (!Objects.equals(snapshot.getActiveOrderId(), allocation.getActiveOrderId())
                || !Objects.equals(snapshot.getWorkOrderId(), allocation.getWorkOrderId())
                || !Objects.equals(snapshot.getProcessId(), allocation.getProcessId())
                || !Objects.equals(snapshot.getRouteId(), binding.getRouteId())
                || !Objects.equals(snapshot.getRouteProcessId(), allocation.getRouteProcessId())
                || !Objects.equals(snapshot.getRouteProcessId(), event.getRouteProcessId()))) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_BINDING_REQUIRED, allocation.getRouteProcessId());
        }
        Long formalNode = snapshot != null && snapshot.getPublishedRouteProcessId() != null
                ? snapshot.publishedNodeId() : allocation.getRouteProcessId();
        if (binding.getRouteProcessId() == null
                || !Objects.equals(formalNode, binding.getRouteProcessId())
                || !Objects.equals(allocation.getProcessId(), event.getProcessId())
                || event.getRouteId() != null && binding.getRouteId() != null
                && !Objects.equals(event.getRouteId(), binding.getRouteId())
                || !Objects.equals(USE_TYPE_BATCH, binding.getUseType())
                || StrUtil.isBlank(binding.getBatchRecordReportId())
                || !Objects.equals(RECORD_CATEGORY_BATCH_RECORD, binding.getRecordCategory())
                || Objects.equals(FORM_SLOT_TYPE_PROCESS_INSPECTION, binding.getFormSlotType())
                || Objects.equals(FORM_SLOT_TYPE_LOSS_REPORT, binding.getFormSlotType())
                || binding.getBatchRecordDefinitionId() == null
                || binding.getBatchRecordVersionId() == null) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_BINDING_REQUIRED, allocation.getRouteProcessId());
        }
        return binding;
    }

    private MesProRouteFlowProcessBatchRecordDO requireFormalBinding(Long routeProcessId) {
        List<MesProRouteFlowProcessBatchRecordDO> formalBindings =
                bindingMapper.selectListByRouteProcessIdsAndUseType(List.of(routeProcessId), USE_TYPE_BATCH)
                .stream()
                .filter(binding -> StrUtil.isNotBlank(binding.getBatchRecordReportId()))
                .filter(binding -> Objects.equals(RECORD_CATEGORY_BATCH_RECORD, binding.getRecordCategory()))
                .filter(binding -> !Objects.equals(FORM_SLOT_TYPE_PROCESS_INSPECTION, binding.getFormSlotType()))
                .filter(binding -> !Objects.equals(FORM_SLOT_TYPE_LOSS_REPORT, binding.getFormSlotType()))
                .filter(binding -> binding.getBatchRecordDefinitionId() != null)
                .filter(binding -> binding.getBatchRecordVersionId() != null)
                .toList();
        if (formalBindings.size() != 1) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_BINDING_REQUIRED, routeProcessId);
        }
        return formalBindings.get(0);
    }

    private MesProBatchRecordExecutionOpenOrCreateByContextReqVO toOpenReq(
            MesTeamLeaderBatchRecordBackfillCommand command,
            MesProWorkOrderDO workOrder,
            MesProRouteFlowProcessBatchRecordDO binding) {
        MesProcessPoolReportAllocationDO allocation = command.getAllocation();
        return new MesProBatchRecordExecutionOpenOrCreateByContextReqVO()
                .setWorkOrderId(workOrder.getId())
                .setRouteId(binding.getRouteId())
                .setBatchExecutionId(command.getBatchExecutionId())
                .setProcessId(allocation.getProcessId())
                .setRouteProcessId(binding.getRouteProcessId())
                .setTaskId(command.getBatchExecutionTaskId())
                .setBatchRecordReportId(binding.getBatchRecordReportId())
                .setInstanceScope(binding.getInstanceScope())
                .setSharedFormKey(binding.getSharedFormKey())
                .setFormSlotType(binding.getFormSlotType())
                .setRecordCategory(binding.getRecordCategory())
                .setValidationProfile(binding.getValidationProfile())
                .setRecordbookEnabled(binding.getRecordbookEnabled())
                .setPermissionScopeId(binding.getPermissionScopeId())
                .setRouteBindingId(binding.getId())
                .setRouteBindingSnapshotHash(binding.getRecordCategorySnapshotHash())
                .setArchiveVisibility(binding.getArchiveVisibility())
                .setSlotConfigSnapshotHash(binding.getSlotConfigSnapshotHash())
                .setBatchCode(StrUtil.trim(workOrder.getBatchCode()));
    }

    private void validateExecutionContext(MesTeamLeaderBatchRecordBackfillCommand command,
                                          MesProWorkOrderDO workOrder,
                                          MesProRouteFlowProcessBatchRecordDO binding,
                                          MesProBatchRecordExecutionDO execution) {
        if (!Objects.equals(workOrder.getId(), execution.getWorkOrderId())
                || !Objects.equals(binding.getRouteProcessId(), execution.getRouteProcessId())
                || !Objects.equals(binding.getBatchRecordReportId(), execution.getBatchRecordReportId())
                || !Objects.equals(binding.getBatchRecordDefinitionId(), execution.getBatchRecordDefinitionId())
                || !Objects.equals(binding.getBatchRecordVersionId(), execution.getBatchRecordVersionId())
                || !Objects.equals(RECORD_CATEGORY_BATCH_RECORD, execution.getRecordCategory())) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_EXECUTION_REQUIRED, binding.getBatchRecordReportId());
        }
        if (command.getBatchExecutionId() != null
                && (!Objects.equals(command.getBatchExecutionId(), execution.getBatchExecutionId())
                || !Objects.equals(command.getBatchExecutionTaskId(), execution.getTaskId()))) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_EXECUTION_REQUIRED, binding.getBatchRecordReportId());
        }
    }

    private SnapshotField requireTargetField(MesProRouteFlowProcessBatchRecordDO binding,
                                             MesProBatchRecordCellLinkRuleDO rule,
                                             Map<String, SnapshotField> fields) {
        SnapshotField field = fields.get(cellKey(rule.getTargetRowIndex(), rule.getTargetColumnIndex()));
        if (field == null) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_FIELD_MAPPING_REQUIRED,
                    binding.getRouteProcessId(), binding.getBatchRecordReportId(), rule.getTargetCellKey());
        }
        return field;
    }

    private MesProBatchRecordExecutionFieldAuditChange toChange(
            MesProProcessPoolEventDO event,
            List<MesProcessPoolReportAllocationDO> allocations,
            MesProRouteFlowProcessBatchRecordDO binding,
            MesProBatchRecordCellLinkRuleDO rule,
            Map<String, SnapshotField> fields,
            Map<String, JsonNode> currentValues,
            Map<Long, MesProProcessPoolEventDO> sourceEventMap,
            Map<Long, MesProcessPoolSubmissionReviewDO> reviewMap,
            Map<Long, JsonNode> payloadCache,
            Map<String, MesProductionPickListSourceService.ResolvedValue> pickListValues) {
        String sourceType = StrUtil.trim(rule.getSourceType());
        if (StrUtil.isBlank(rule.getSourceFieldCode())) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_FIELD_MAPPING_REQUIRED,
                    binding.getRouteProcessId(), binding.getBatchRecordReportId(), rule.getSourceFieldCode());
        }
        SnapshotField field = requireTargetField(binding, rule, fields);
        Object value;
        if (SOURCE_TYPE_PRODUCTION_PICK_LIST.equals(sourceType)) {
            MesProductionPickListSourceService.ResolvedValue resolved = pickListValues.get(rule.getSourceFieldCode());
            if (resolved == null) {
                throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED,
                        event.getId(), rule.getSourceFieldCode());
            }
            value = resolved.value();
        } else if (SOURCE_TYPE_PROCESS_POOL_REPORT.equals(sourceType)) {
            List<Object> values = allocations.stream()
                    .map(sourceAllocation -> sourceValue(sourceAllocation, rule.getSourceFieldCode(), sourceEventMap,
                            reviewMap, payloadCache))
                    .filter(Objects::nonNull)
                    .toList();
            value = aggregateValue(event, binding, rule, values);
        } else {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_FIELD_MAPPING_REQUIRED,
                    binding.getRouteProcessId(), binding.getBatchRecordReportId(), rule.getSourceFieldCode());
        }
        MesProBatchRecordExecutionFieldAuditValueType valueType = valueType(rule, field);
        Object normalized = normalizeValue(valueType, value);
        String cellKey = cellKey(rule.getTargetRowIndex(), rule.getTargetColumnIndex());
        return new MesProBatchRecordExecutionFieldAuditChange()
                .setFieldPath(field.fieldPath())
                .setFieldKey(field.fieldKey())
                .setRowIndex(rule.getTargetRowIndex())
                .setColumnIndex(rule.getTargetColumnIndex())
                .setValueType(valueType)
                .setNewValueJson(normalized)
                .setNewValueDisplay(displayValue(normalized))
                .setExpectedOldValueHash(oldValueHash(valueType, currentValues.get(cellKey), field.defaultValue()));
    }

    private Object sourceValue(MesProcessPoolReportAllocationDO allocation,
                               String sourceFieldCode,
                               Map<Long, MesProProcessPoolEventDO> sourceEventMap,
                               Map<Long, MesProcessPoolSubmissionReviewDO> reviewMap,
                               Map<Long, JsonNode> payloadCache) {
        if ("allocatedQuantity".equals(sourceFieldCode)) {
            if (allocation.getAllocatedQuantity() == null) {
                throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED,
                        allocation.getEventId(), sourceFieldCode);
            }
            return allocation.getAllocatedQuantity();
        }
        MesProProcessPoolEventDO sourceEvent = sourceEventMap.get(allocation.getEventId());
        if (sourceEvent == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "batchRecordBackfillSourceEvent");
        }
        DeviceScopedSourceField scopedSourceField = parseDeviceScopedSourceField(sourceFieldCode);
        String resolvedSourceFieldCode = scopedSourceField == null
                ? sourceFieldCode : scopedSourceField.baseFieldCode();
        JsonNode payload = null;
        if (scopedSourceField != null) {
            payload = payloadCache.computeIfAbsent(sourceEvent.getId(), ignored -> rawPayload(sourceEvent));
            if (!matchesSelectedDeviceScope(payload, scopedSourceField, sourceEvent.getId(), resolvedSourceFieldCode)) {
                return null;
            }
        }
        if (isReviewSourceField(resolvedSourceFieldCode)) {
            MesProcessPoolSubmissionReviewDO review = reviewMap.get(allocation.getReviewId());
            Object value = review == null ? null : reviewSourceValue(review, resolvedSourceFieldCode);
            if (value == null) {
                throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED,
                        sourceEvent.getId(), resolvedSourceFieldCode);
            }
            return value instanceof java.time.LocalDateTime time ? time.toString() : value;
        }
        Object eventContextValue = eventContextSourceValue(sourceEvent, resolvedSourceFieldCode);
        if (eventContextValue != null) {
            return eventContextValue;
        }
        if (Set.of("operatorUserId", "actualEmployeeId").contains(resolvedSourceFieldCode)) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED,
                    sourceEvent.getId(), resolvedSourceFieldCode);
        }
        if (payload == null) {
            payload = payloadCache.computeIfAbsent(sourceEvent.getId(), ignored -> rawPayload(sourceEvent));
        }
        if ("totalQuantity".equals(resolvedSourceFieldCode)) {
            return reportTotalQuantity(sourceEvent, payload);
        }
        JsonNode node = payloadSourceValue(payload, resolvedSourceFieldCode, scopedSourceField);
        if (node == null || node.isNull() || (node.isTextual() && StrUtil.isBlank(node.asText()))) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED,
                    sourceEvent.getId(), resolvedSourceFieldCode);
        }
        return jsonNodeValue(node);
    }

    private boolean matchesSelectedDeviceScope(JsonNode payload, DeviceScopedSourceField scopedSourceField,
                                               Long eventId, String resolvedSourceFieldCode) {
        JsonNode selectedDevices = payload.path("selectedDevices");
        if (!selectedDevices.isArray()) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED,
                    eventId, resolvedSourceFieldCode);
        }
        if (scopedSourceField.deviceId() != null) {
            for (JsonNode selectedDevice : selectedDevices) {
                if (Objects.equals(longValue(selectedDevice.get("deviceId")), scopedSourceField.deviceId())) {
                    return true;
                }
            }
            return false;
        }
        String expectedDeviceGroupName = StrUtil.trim(scopedSourceField.deviceGroupName());
        if (StrUtil.isBlank(expectedDeviceGroupName)) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED,
                    eventId, resolvedSourceFieldCode);
        }
        for (JsonNode selectedDevice : selectedDevices) {
            if (Objects.equals(StrUtil.trim(text(selectedDevice, "deviceName")), expectedDeviceGroupName)) {
                return true;
            }
        }
        return false;
    }

    private BigDecimal reportTotalQuantity(MesProProcessPoolEventDO sourceEvent, JsonNode payload) {
        return requireReportQuantity(sourceEvent, payload, "outputQuantity")
                .add(requireReportQuantity(sourceEvent, payload, "lossQuantity"));
    }

    private BigDecimal requireReportQuantity(MesProProcessPoolEventDO sourceEvent, JsonNode payload, String fieldName) {
        JsonNode node = payload.get(fieldName);
        if (node == null || node.isNull() || (node.isTextual() && StrUtil.isBlank(node.asText()))) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED, sourceEvent.getId(),
                    "totalQuantity." + fieldName);
        }
        if (node.isNumber()) {
            return node.decimalValue();
        }
        try {
            return new BigDecimal(node.asText());
        } catch (NumberFormatException ex) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED, sourceEvent.getId(),
                    "totalQuantity." + fieldName);
        }
    }

    private DeviceScopedSourceField parseDeviceScopedSourceField(String sourceFieldCode) {
        int groupSeparatorIndex = sourceFieldCode.lastIndexOf(PROCESS_POOL_DEVICE_GROUP_SCOPE_SEPARATOR);
        if (groupSeparatorIndex > 0) {
            String baseFieldCode = sourceFieldCode.substring(0, groupSeparatorIndex);
            if (!supportsDeviceScopedSourceField(baseFieldCode)) {
                return null;
            }
            String rawDeviceGroup = sourceFieldCode.substring(
                    groupSeparatorIndex + PROCESS_POOL_DEVICE_GROUP_SCOPE_SEPARATOR.length());
            return new DeviceScopedSourceField(baseFieldCode, null,
                    decodeProcessPoolDeviceGroupScope(rawDeviceGroup, sourceFieldCode));
        }
        int separatorIndex = sourceFieldCode.lastIndexOf(PROCESS_POOL_DEVICE_SCOPE_SEPARATOR);
        if (separatorIndex <= 0) {
            return null;
        }
        String baseFieldCode = sourceFieldCode.substring(0, separatorIndex);
        if (!supportsDeviceScopedSourceField(baseFieldCode)) {
            return null;
        }
        String rawDeviceId = sourceFieldCode.substring(
                separatorIndex + PROCESS_POOL_DEVICE_SCOPE_SEPARATOR.length());
        try {
            return new DeviceScopedSourceField(baseFieldCode, Long.valueOf(rawDeviceId), null);
        } catch (NumberFormatException ex) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED, -1L, sourceFieldCode);
        }
    }

    private boolean supportsDeviceScopedSourceField(String baseFieldCode) {
        return baseFieldCode.startsWith("selectedDevice.")
                || baseFieldCode.startsWith("deviceMeteringValidity.")
                || baseFieldCode.startsWith("deviceParameterReadings.")
                || baseFieldCode.startsWith("equipmentParameterRules.");
    }

    private String decodeProcessPoolDeviceGroupScope(String rawDeviceGroup, String sourceFieldCode) {
        String normalized = StrUtil.trim(rawDeviceGroup);
        if (StrUtil.isBlank(normalized)) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED, -1L, sourceFieldCode);
        }
        int paddingLength = (4 - normalized.length() % 4) % 4;
        String padded = normalized + "=".repeat(paddingLength);
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(padded), StandardCharsets.UTF_8);
            if (StrUtil.isBlank(decoded)) {
                throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED, -1L, sourceFieldCode);
            }
            return StrUtil.trim(decoded);
        } catch (IllegalArgumentException ex) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED, -1L, sourceFieldCode);
        }
    }

    private boolean isPickListRule(MesProBatchRecordCellLinkRuleDO rule) {
        return SOURCE_TYPE_PRODUCTION_PICK_LIST.equals(StrUtil.trim(rule.getSourceType()));
    }

    private Map<String, MesProductionPickListSourceService.ResolvedValue> resolvePickListValues(
            MesTeamLeaderBatchRecordBackfillCommand command,
            MesProWorkOrderDO workOrder,
            MesProRouteFlowProcessBatchRecordDO binding,
            List<MesProBatchRecordCellLinkRuleDO> rules) {
        Map<String, MesProductionPickListSourceService.ResolvedValue> result = new LinkedHashMap<>();
        for (MesProBatchRecordCellLinkRuleDO rule : rules) {
            if (!isPickListRule(rule)) {
                continue;
            }
            Long dccProjectCodeId = requireDccProjectCodeId(command);
            result.computeIfAbsent(rule.getSourceFieldCode(), fieldCode -> productionPickListSourceService.resolveValue(
                    new MesProductionPickListSourceService.ResolveCommand(binding.getRouteId(),
                            binding.getRouteProcessId(), workOrder.getProductId(), dccProjectCodeId,
                            command.getPickListBindingId(),
                            workOrder.getCode(), fieldCode)));
        }
        return Map.copyOf(result);
    }

    private Long requireDccProjectCodeId(MesTeamLeaderBatchRecordBackfillCommand command) {
        if (command.getDccProjectCodeId() == null || command.getDccProjectCodeId() <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "batchRecordBackfill.dccProjectCodeId");
        }
        return command.getDccProjectCodeId();
    }

    private Object eventContextSourceValue(MesProProcessPoolEventDO sourceEvent, String sourceFieldCode) {
        return switch (sourceFieldCode) {
            case "operatorUserId" -> sourceEvent.getDeviceAccountId();
            case "actualEmployeeId" -> sourceEvent.getActualEmployeeId();
            case "deviceAccountId" -> sourceEvent.getDeviceAccountId();
            case "deviceId" -> sourceEvent.getDeviceId();
            case "workstationId" -> sourceEvent.getWorkstationId();
            case "serverSubmitTime" -> sourceEvent.getServerSubmitTime() == null
                    ? null : sourceEvent.getServerSubmitTime().toString();
            case "signatureId" -> sourceEvent.getSignatureId();
            case "signatureUserId" -> sourceEvent.getSignatureUserId();
            default -> null;
        };
    }

    private boolean isReviewSourceField(String sourceFieldCode) {
        return Set.of("reviewedAt", "reviewSignatureId", "reviewSignatureUserId")
                .contains(StrUtil.trim(sourceFieldCode));
    }

    private Object reviewSourceValue(MesProcessPoolSubmissionReviewDO review, String sourceFieldCode) {
        return switch (StrUtil.trim(sourceFieldCode)) {
            case "reviewedAt" -> review.getReviewedAt();
            case "reviewSignatureId" -> review.getReviewSignatureId();
            case "reviewSignatureUserId" -> review.getReviewSignatureUserId();
            default -> null;
        };
    }

    private JsonNode payloadSourceValue(JsonNode payload, String sourceFieldCode,
                                        DeviceScopedSourceField scopedSourceField) {
        if (sourceFieldCode.startsWith("selectedDevice.")) {
            JsonNode selectedDevice = selectedDevice(payload, scopedSourceField);
            return selectedDevice == null ? null
                    : selectedDevice.get(sourceFieldCode.substring("selectedDevice.".length()));
        }
        if (sourceFieldCode.startsWith("deviceParameterReadings.")) {
            return nestedParameterArrayValue(payload.path("deviceParameterReadings"),
                    sourceFieldCode.substring("deviceParameterReadings.".length()), scopedSourceField);
        }
        if (sourceFieldCode.startsWith("equipmentParameterRules.")) {
            return equipmentParameterRuleValue(payload.path("equipmentParameterRules"),
                    sourceFieldCode.substring("equipmentParameterRules.".length()), scopedSourceField);
        }
        if (sourceFieldCode.startsWith("clearanceConfirmations.")) {
            return keyedArrayValue(payload.path("clearanceConfirmations"),
                    sourceFieldCode.substring("clearanceConfirmations.".length()), "key");
        }
        if (sourceFieldCode.startsWith("deviceMeteringValidity.")) {
            return deviceMeteringValidityValue(payload, sourceFieldCode.substring("deviceMeteringValidity.".length()),
                    scopedSourceField);
        }
        return payload.get(sourceFieldCode);
    }

    private JsonNode nestedParameterArrayValue(JsonNode arrayNode, String parameterAndProperty,
                                               DeviceScopedSourceField scopedSourceField) {
        int split = parameterAndProperty.lastIndexOf('.');
        if (split <= 0 || split >= parameterAndProperty.length() - 1 || !arrayNode.isArray()) {
            return null;
        }
        String parameterCode = parameterAndProperty.substring(0, split);
        String property = parameterAndProperty.substring(split + 1);
        for (JsonNode item : arrayNode) {
            if (parameterCode.equals(text(item, "parameterCode"))
                    && parameterItemMatchesScope(item, scopedSourceField)) {
                JsonNode value = item.get(property);
                if ((value == null || value.isNull()) && "value".equals(property)) {
                    value = item.get("textValue");
                }
                return value;
            }
        }
        return null;
    }

    private JsonNode equipmentParameterRuleValue(JsonNode root, String parameterAndProperty,
                                                 DeviceScopedSourceField scopedSourceField) {
        int split = parameterAndProperty.lastIndexOf('.');
        if (split <= 0 || split >= parameterAndProperty.length() - 1 || !root.isObject()) {
            return null;
        }
        String parameterCode = parameterAndProperty.substring(0, split);
        String property = parameterAndProperty.substring(split + 1);
        var entries = root.fields();
        while (entries.hasNext()) {
            Map.Entry<String, JsonNode> entry = entries.next();
            JsonNode rules = entry.getValue();
            if (!rules.isArray()) {
                continue;
            }
            for (JsonNode rule : rules) {
                if (parameterCode.equals(text(rule, "parameterCode"))
                        && equipmentRuleMatchesScope(entry.getKey(), rule, scopedSourceField)) {
                    return rule.get(property);
                }
            }
        }
        return null;
    }

    private boolean parameterItemMatchesScope(JsonNode item, DeviceScopedSourceField scopedSourceField) {
        if (scopedSourceField == null) {
            return true;
        }
        if (scopedSourceField.deviceId() != null) {
            Long itemDeviceId = longValue(item.get("deviceId"));
            return itemDeviceId == null || Objects.equals(itemDeviceId, scopedSourceField.deviceId());
        }
        String expectedDeviceName = StrUtil.trim(scopedSourceField.deviceGroupName());
        String itemDeviceName = StrUtil.trim(text(item, "deviceName"));
        return StrUtil.isBlank(itemDeviceName) || Objects.equals(itemDeviceName, expectedDeviceName);
    }

    private boolean equipmentRuleMatchesScope(String groupKey, JsonNode rule,
                                              DeviceScopedSourceField scopedSourceField) {
        if (scopedSourceField == null) {
            return true;
        }
        if (scopedSourceField.deviceId() != null) {
            Long itemDeviceId = longValue(rule.get("deviceId"));
            return itemDeviceId == null || Objects.equals(itemDeviceId, scopedSourceField.deviceId());
        }
        String expectedDeviceName = StrUtil.trim(scopedSourceField.deviceGroupName());
        String ruleDeviceName = StrUtil.trim(text(rule, "deviceName"));
        if (StrUtil.isNotBlank(ruleDeviceName)) {
            return Objects.equals(ruleDeviceName, expectedDeviceName);
        }
        String normalizedGroupKey = StrUtil.trim(groupKey);
        return StrUtil.isBlank(normalizedGroupKey)
                || Objects.equals(normalizedGroupKey, expectedDeviceName)
                || normalizedGroupKey.startsWith(expectedDeviceName + " / ");
    }

    private JsonNode keyedArrayValue(JsonNode arrayNode, String keyAndProperty, String keyField) {
        int split = keyAndProperty.lastIndexOf('.');
        if (split <= 0 || split >= keyAndProperty.length() - 1 || !arrayNode.isArray()) {
            return null;
        }
        String key = keyAndProperty.substring(0, split);
        String property = keyAndProperty.substring(split + 1);
        for (JsonNode item : arrayNode) {
            if (key.equals(text(item, keyField))) {
                return item.get(property);
            }
        }
        return null;
    }

    private JsonNode selectedDevice(JsonNode payload, DeviceScopedSourceField scopedSourceField) {
        JsonNode selectedDevices = payload.path("selectedDevices");
        if (!selectedDevices.isArray()) return null;
        for (JsonNode item : selectedDevices) {
            if (scopedSourceField != null && scopedSourceField.deviceId() != null
                    && Objects.equals(scopedSourceField.deviceId(), longValue(item.get("deviceId")))) return item;
            if (scopedSourceField != null && scopedSourceField.deviceId() == null
                    && Objects.equals(StrUtil.trim(scopedSourceField.deviceGroupName()),
                    StrUtil.trim(text(item, "deviceName")))) return item;
        }
        return selectedDevices.size() == 1 ? selectedDevices.get(0) : null;
    }

    private JsonNode deviceMeteringValidityValue(JsonNode payload, String property,
                                                  DeviceScopedSourceField scopedSourceField) {
        JsonNode arrayNode = payload.path("deviceMeteringValidity");
        if (!arrayNode.isArray()) {
            return null;
        }
        JsonNode selectedDevice = selectedDevice(payload, scopedSourceField);
        Long selectedDeviceId = selectedDevice == null ? null : longValue(selectedDevice.get("deviceId"));
        JsonNode single = null;
        int count = 0;
        for (JsonNode item : arrayNode) {
            count += 1;
            single = item;
            if (selectedDeviceId != null && Objects.equals(selectedDeviceId, longValue(item.get("deviceId")))) {
                return item.get(property);
            }
        }
        return count == 1 ? single.get(property) : null;
    }

    private Object jsonNodeValue(JsonNode node) {
        if (node.isNumber()) {
            return node.decimalValue();
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        return node.asText();
    }

    private Object aggregateValue(MesProProcessPoolEventDO event,
                                  MesProRouteFlowProcessBatchRecordDO binding,
                                  MesProBatchRecordCellLinkRuleDO rule,
                                  List<Object> values) {
        if (values.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED, event.getId(),
                    rule.getSourceFieldCode());
        }
        String strategy = StrUtil.trim(rule.getAggregationStrategy());
        if (Set.of("operatorUserId", "actualEmployeeId").contains(StrUtil.trim(rule.getSourceFieldCode()))
                && StrUtil.isNotBlank(strategy) && !Set.of("FIRST", "LAST").contains(strategy.toUpperCase())) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_FIELD_MAPPING_REQUIRED,
                    binding.getRouteProcessId(), binding.getBatchRecordReportId(), rule.getSourceFieldCode());
        }
        if (StrUtil.isBlank(strategy)) {
            if (values.size() == 1) {
                return values.get(0);
            }
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_FIELD_MAPPING_REQUIRED,
                    binding.getRouteProcessId(), binding.getBatchRecordReportId(), rule.getSourceFieldCode());
        }
        return switch (strategy.toUpperCase()) {
            case "SUM" -> sumValues(event, binding, rule, values);
            case "LIST" -> joinValues(values);
            case "DISTINCT_LIST" -> joinDistinctValues(values);
            case "FIRST" -> values.get(0);
            case "LAST" -> values.get(values.size() - 1);
            case "MIN" -> minValue(event, binding, rule, values);
            case "MAX" -> maxValue(event, binding, rule, values);
            default -> throw exception(PRO_PROCESS_POOL_BATCH_RECORD_FIELD_MAPPING_REQUIRED,
                    binding.getRouteProcessId(), binding.getBatchRecordReportId(), rule.getSourceFieldCode());
        };
    }

    private BigDecimal sumValues(MesProProcessPoolEventDO event,
                                 MesProRouteFlowProcessBatchRecordDO binding,
                                 MesProBatchRecordCellLinkRuleDO rule,
                                 List<Object> values) {
        BigDecimal total = BigDecimal.ZERO;
        for (Object value : values) {
            total = total.add(toDecimal(event, binding, rule, value));
        }
        return total;
    }

    private BigDecimal minValue(MesProProcessPoolEventDO event,
                                MesProRouteFlowProcessBatchRecordDO binding,
                                MesProBatchRecordCellLinkRuleDO rule,
                                List<Object> values) {
        return values.stream()
                .map(value -> toDecimal(event, binding, rule, value))
                .min(BigDecimal::compareTo)
                .orElseThrow(() -> exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED,
                        event.getId(), rule.getSourceFieldCode()));
    }

    private BigDecimal maxValue(MesProProcessPoolEventDO event,
                                MesProRouteFlowProcessBatchRecordDO binding,
                                MesProBatchRecordCellLinkRuleDO rule,
                                List<Object> values) {
        return values.stream()
                .map(value -> toDecimal(event, binding, rule, value))
                .max(BigDecimal::compareTo)
                .orElseThrow(() -> exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED,
                        event.getId(), rule.getSourceFieldCode()));
    }

    private BigDecimal toDecimal(MesProProcessPoolEventDO event,
                                 MesProRouteFlowProcessBatchRecordDO binding,
                                 MesProBatchRecordCellLinkRuleDO rule,
                                 Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException ex) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_FIELD_MAPPING_REQUIRED,
                    binding.getRouteProcessId(), binding.getBatchRecordReportId(), rule.getSourceFieldCode());
        }
    }

    private String joinValues(List<Object> values) {
        List<String> tokens = new ArrayList<>();
        for (Object value : values) {
            tokens.add(displayValue(value));
        }
        return String.join(",", tokens);
    }

    private String joinDistinctValues(List<Object> values) {
        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        for (Object value : values) {
            tokens.add(displayValue(value));
        }
        return String.join(",", tokens);
    }

    private JsonNode rawPayload(MesProProcessPoolEventDO event) {
        if (StrUtil.isBlank(event.getRawPayload())) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED, event.getId(), "*");
        }
        try {
            return JsonUtils.getObjectMapper().readTree(event.getRawPayload());
        } catch (Exception ex) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_SOURCE_VALUE_REQUIRED, event.getId(), "*");
        }
    }

    private Map<String, SnapshotField> snapshotFields(String executionSnapshotJson) {
        Map<String, SnapshotField> result = new LinkedHashMap<>();
        try {
            JsonNode fields = JsonUtils.getObjectMapper().readTree(executionSnapshotJson).path("fields");
            if (!fields.isArray()) {
                return result;
            }
            for (JsonNode field : fields) {
                Integer rowIndex = integer(field, "rowIndex");
                Integer columnIndex = integer(field, "columnIndex");
                String fieldPath = text(field, "fieldPath");
                String fieldKey = text(field, "fieldKey");
                if (rowIndex != null && columnIndex != null && StrUtil.isNotBlank(fieldPath)
                        && StrUtil.isNotBlank(fieldKey)) {
                    result.put(cellKey(rowIndex, columnIndex), new SnapshotField(fieldPath, fieldKey,
                            valueType(text(field, "valueType")), snapshotDefaultValue(field)));
                }
            }
            return result;
        } catch (Exception ex) {
            return result;
        }
    }

    private Map<String, JsonNode> currentValues(String cellValuesJson) {
        Map<String, JsonNode> result = new LinkedHashMap<>();
        if (StrUtil.isBlank(cellValuesJson)) {
            return result;
        }
        try {
            JsonNode cells = JsonUtils.getObjectMapper().readTree(cellValuesJson);
            if (!cells.isArray()) {
                return result;
            }
            for (JsonNode cell : cells) {
                Integer rowIndex = integer(cell, "rowIndex");
                Integer columnIndex = integer(cell, "columnIndex");
                if (rowIndex != null && columnIndex != null) {
                    JsonNode value = cell.get("value");
                    result.put(cellKey(rowIndex, columnIndex),
                            value == null || value.isMissingNode() ? NullNode.instance : value.deepCopy());
                }
            }
            return result;
        } catch (Exception ex) {
            return result;
        }
    }

    private JsonNode snapshotDefaultValue(JsonNode field) {
        JsonNode defaultValue = field.get("defaultValue");
        if (defaultValue != null && !defaultValue.isMissingNode()) {
            return defaultValue.deepCopy();
        }
        JsonNode value = field.get("value");
        return value == null || value.isMissingNode() ? NullNode.instance : value.deepCopy();
    }

    private String oldValueHash(MesProBatchRecordExecutionFieldAuditValueType valueType,
                                JsonNode currentValue,
                                JsonNode defaultValue) {
        JsonNode oldValue = oldValueNode(currentValue == null ? defaultValue : currentValue, valueType);
        String canonical = oldValue == null || oldValue.isNull() || oldValue.isMissingNode()
                ? "null"
                : MesProBatchRecordExecutionFieldAuditHasher.canonicalizeTypedValue(valueType, oldValue);
        return MesProBatchRecordExecutionFieldAuditHasher.hashCanonicalTypedValue(canonical);
    }

    private JsonNode oldValueNode(JsonNode value, MesProBatchRecordExecutionFieldAuditValueType valueType) {
        if (value == null || value.isNull() || value.isMissingNode()) {
            return NullNode.instance;
        }
        if (!value.isTextual()) {
            return value;
        }
        String text = value.textValue();
        if (StrUtil.isBlank(text)
                && valueType != MesProBatchRecordExecutionFieldAuditValueType.STRING
                && valueType != MesProBatchRecordExecutionFieldAuditValueType.NULL) {
            if (valueType == MesProBatchRecordExecutionFieldAuditValueType.BOOLEAN) {
                return BooleanNode.FALSE;
            }
            return NullNode.instance;
        }
        if (valueType == MesProBatchRecordExecutionFieldAuditValueType.NUMBER) {
            return DecimalNode.valueOf(MesProBatchRecordExecutionFieldAuditHasher.normalizeNumber(new BigDecimal(text)));
        }
        if (valueType == MesProBatchRecordExecutionFieldAuditValueType.BOOLEAN) {
            return JsonNodeFactory.instance.booleanNode(Boolean.parseBoolean(text));
        }
        return TextNode.valueOf(text);
    }

    private MesProBatchRecordExecutionFieldAuditValueType valueType(MesProBatchRecordCellLinkRuleDO rule,
                                                                    SnapshotField field) {
        String raw = StrUtil.blankToDefault(rule.getTargetValueType(),
                field.valueType() == null ? null : field.valueType().name());
        if (StrUtil.isBlank(raw)) {
            return MesProBatchRecordExecutionFieldAuditValueType.STRING;
        }
        try {
            return MesProBatchRecordExecutionFieldAuditValueType.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            throw exception(PRO_PROCESS_POOL_BATCH_RECORD_FIELD_MAPPING_REQUIRED,
                    rule.getScopeId(), rule.getTargetReportId(), rule.getTargetCellKey());
        }
    }

    private MesProBatchRecordExecutionFieldAuditValueType valueType(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        try {
            return MesProBatchRecordExecutionFieldAuditValueType.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private Object normalizeValue(MesProBatchRecordExecutionFieldAuditValueType valueType, Object value) {
        if (valueType == MesProBatchRecordExecutionFieldAuditValueType.NUMBER) {
            if (value instanceof BigDecimal decimal) {
                return decimal;
            }
            return new BigDecimal(String.valueOf(value));
        }
        if (valueType == MesProBatchRecordExecutionFieldAuditValueType.BOOLEAN && value instanceof Boolean bool) {
            return bool;
        }
        if (valueType == MesProBatchRecordExecutionFieldAuditValueType.BOOLEAN && value instanceof Number number) {
            return number.intValue() == 1;
        }
        if (valueType == MesProBatchRecordExecutionFieldAuditValueType.BOOLEAN) {
            String text = StrUtil.trim(String.valueOf(value));
            if ("1".equals(text) || "true".equalsIgnoreCase(text)) {
                return true;
            }
            if ("0".equals(text) || "false".equalsIgnoreCase(text)) {
                return false;
            }
        }
        return String.valueOf(value);
    }

    private String displayValue(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().toPlainString();
        }
        return String.valueOf(value);
    }

    private Map<Long, MesProProcessPoolEventDO> sourceEventMap(List<MesProProcessPoolEventDO> sourceEvents) {
        Map<Long, MesProProcessPoolEventDO> result = new LinkedHashMap<>();
        for (MesProProcessPoolEventDO sourceEvent : sourceEvents) {
            result.putIfAbsent(sourceEvent.getId(), sourceEvent);
        }
        return result;
    }

    private Map<Long, MesProcessPoolSubmissionReviewDO> reviewMap(
            List<MesProcessPoolSubmissionReviewDO> reviews) {
        Map<Long, MesProcessPoolSubmissionReviewDO> result = new LinkedHashMap<>();
        for (MesProcessPoolSubmissionReviewDO review : reviews) {
            if (review == null || review.getId() == null) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "batchRecordBackfillReviews");
            }
            MesProcessPoolSubmissionReviewDO existing = result.putIfAbsent(review.getId(), review);
            if (existing != null && !existing.equals(review)) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "batchRecordBackfillReviews");
            }
        }
        return result;
    }

    private String aggregateHash(MesTeamLeaderBatchRecordBackfillCommand command,
                                 List<MesProProcessPoolEventDO> sourceEvents,
                                 List<MesProcessPoolReportAllocationDO> allocations) {
        if (StrUtil.isNotBlank(command.getAggregateHash())) {
            return StrUtil.trim(command.getAggregateHash());
        }
        if (sourceEvents.size() == 1 && allocations.size() == 1) {
            return "agg-single-" + sourceEvents.get(0).getId() + "-" + allocations.get(0).getId();
        }
        StringBuilder canonical = new StringBuilder();
        for (MesProProcessPoolEventDO sourceEvent : sourceEvents) {
            canonical.append("event:")
                    .append(sourceEvent.getId()).append('|')
                    .append(sourceEvent.getRawPayload() == null ? "" : sourceEvent.getRawPayload()).append('\n');
        }
        for (MesProcessPoolReportAllocationDO sourceAllocation : allocations) {
            canonical.append("allocation:")
                    .append(sourceAllocation.getId()).append('|')
                    .append(sourceAllocation.getEventId()).append('|')
                    .append(sourceAllocation.getAllocatedQuantity()).append('|')
                    .append(sourceAllocation.getConfirmedAt()).append('\n');
        }
        return sha256(canonical.toString());
    }

    private String idempotencyKey(MesTeamLeaderBatchRecordBackfillCommand command,
                                  MesProProcessPoolEventDO event,
                                  MesProcessPoolReportAllocationDO allocation,
                                  String aggregateHash,
                                  Map<String, MesProductionPickListSourceService.ResolvedValue> pickListValues) {
        String base = StrUtil.isNotBlank(command.getIdempotencyKey())
                ? StrUtil.trim(command.getIdempotencyKey())
                : "PROCESS_POOL_REPORT_BACKFILL_AGG:" + allocation.getWorkOrderId()
                + ":" + allocation.getRouteProcessId()
                + ":" + allocation.getProcessId()
                + ":" + aggregateHash;
        String canonical = base;
        // This adapter key already includes the entire frozen receipt and exact mapping identity.
        if (command.getSourceAuditReasonText() != null) {
            if (!isSha256Hex(base)) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "completionBackfill.idempotencyKey");
            }
            return base;
        }
        if (!pickListValues.isEmpty()) {
            String pickEvidence = pickListValues.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + entry.getValue().evidenceHash())
                .reduce((left, right) -> left + "|" + right)
                .orElseThrow();
            canonical = base + ":PICK:" + sha256(pickEvidence);
        }
        return isSha256Hex(canonical) ? canonical : sha256(canonical);
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(bytes.length * 2);
            for (byte item : bytes) {
                result.append(String.format("%02x", item));
            }
            return result.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 digest is unavailable", ex);
        }
    }

    private boolean isSha256Hex(String value) {
        return value != null && value.length() == FIELD_AUDIT_IDEMPOTENCY_KEY_LENGTH && value.matches("[0-9a-f]{64}");
    }

    private static String cellKey(Integer rowIndex, Integer columnIndex) {
        return rowIndex + ":" + columnIndex;
    }

    private static Integer integer(JsonNode node, String fieldName) {
        JsonNode value = node.get(fieldName);
        return value == null || !value.isNumber() ? null : value.intValue();
    }

    private static Long longValue(JsonNode node) {
        return node == null || node.isNull() || !node.isNumber() ? null : node.longValue();
    }

    private static String text(JsonNode node, String fieldName) {
        JsonNode value = node.get(fieldName);
        return value == null || value.isNull() ? null : value.asText();
    }

    private record SnapshotField(String fieldPath, String fieldKey,
                                 MesProBatchRecordExecutionFieldAuditValueType valueType,
                                 JsonNode defaultValue) {
    }

    private record DeviceScopedSourceField(String baseFieldCode, Long deviceId, String deviceGroupName) {
    }
}
