package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFormalProductionPickListSourceResolver;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesPqcSamplingRecalculation;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionProgress;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderTransferTraceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolWorkOrderAbnormalDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.materialstock.MesWmMaterialStockDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderTransferTraceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolWorkOrderAbnormalMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.materialstock.MesWmMaterialStockMapper;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONException;
import com.alibaba.fastjson.JSONObject;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
public class MesOrderReleaseCompletenessServiceImpl implements MesOrderReleaseCompletenessService {

    private static final String RESULT_PASS = "PASS";
    private static final String RESULT_BLOCKER = "BLOCKER";
    private static final String RESULT_NOT_APPLICABLE = "NOT_APPLICABLE";
    private static final String SEVERITY_INFO = "INFO";
    private static final String SEVERITY_BLOCKER = "BLOCKER";
    private static final String MODULE_QMS = "QMS";
    private static final String MODULE_MES = "MES";
    private static final String MODULE_WMS = "WMS";
    private static final String STATUS_CLOSED = "CLOSED";
    private static final int PQC_DEFAULT_ROUND_NO = 1;
    private static final Set<String> PQC_INSPECTION_RESULTS = Set.of(
            MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS,
            MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE);
    private static final Set<String> ACCEPTED_NONCONFORMANCE_DISPOSITIONS = Set.of(
            MesProEdhrNonconformanceReviewService.DISPOSITION_CONCESSION_RELEASE,
            MesProEdhrNonconformanceReviewService.DISPOSITION_REWORK,
            MesProEdhrNonconformanceReviewService.DISPOSITION_VOID);
    private static final Set<String> REQUIRED_INVENTORY_SOURCE_TYPES = Set.of(
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_TRANSFER,
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_SHIPMENT,
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_BATCH_TRACE);
    private static final Set<String> INVENTORY_SOURCE_TYPES = Set.of(
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_TRANSFER,
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_SHIPMENT,
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_REPLENISHMENT,
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_RETURN,
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_BATCH_TRACE);
    private static final Set<String> MOVEMENT_SOURCE_TYPES_REQUIRING_CLOSED_STATUS = Set.of(
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_TRANSFER,
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_SHIPMENT,
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_REPLENISHMENT,
            MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_RETURN);
    private static final Set<String> CLOSED_SOURCE_STATUSES = Set.of("CLOSED", "COMPLETED", "FINISHED", "4");

    @Resource
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Resource
    private MesPqcInspectionTaskMapper pqcInspectionTaskMapper;
    @Resource
    private MesPqcConcessionProgressResolver concessionProgressResolver;
    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper qaProcessMapper;
    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper qaItemMapper;
    @Resource
    private MesQaInspectionRegulationVersionMapper regulationVersionMapper;
    @Resource
    private MesProcessPoolWorkOrderAbnormalMapper workOrderAbnormalMapper;
    @Resource
    private MesProcessPoolActiveOrderTransferTraceMapper transferTraceMapper;
    @Resource
    private MesWmMaterialStockMapper materialStockMapper;
    @Resource
    private MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    @Resource
    private MesPqcInspectionPieceDetailMapper pqcPieceDetailMapper;
    @Resource
    private MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;
    @Resource
    private MesProEdhrNonconformanceReviewMapper nonconformanceReviewMapper;
    @Resource
    private MesPqcSamplingRecalculation pqcSamplingRecalculation;

    @Override
    public MesOrderReleaseCompletenessCheck evaluateInspectionResult(MesProEdhrBatchExecutionDO batch) {
        MesProcessPoolActiveOrderDO activeOrder = requireActiveOrder(batch,
                MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT, "检验结果检查", "INSPECTION", MODULE_QMS);
        if (activeOrder == null) {
            return activeOrderMissing(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT,
                    "检验结果检查", "INSPECTION", MODULE_QMS, batch);
        }
        List<MesPqcInspectionTaskDO> tasks = pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId());
        if (CollUtil.isEmpty(tasks)) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT, "检验结果检查",
                    "INSPECTION", MODULE_QMS, "PQC_INSPECTION_TASK", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), "未找到该活跃订单的正式 PQC 检验任务",
                    "先按发布 QA 规程生成并提交/确认 PQC 检验任务");
        }
        Set<Long> concessionTaskIds = concessionProgressResolver.completedTaskIds(activeOrder, tasks);
        List<Long> incomplete = tasks.stream()
                .filter(task -> !MesPqcInspectionProgress.isCompleted(task, concessionTaskIds))
                .map(MesPqcInspectionTaskDO::getId)
                .toList();
        if (!incomplete.isEmpty()) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT, "检验结果检查",
                    "INSPECTION", MODULE_QMS, "PQC_INSPECTION_TASK", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), summarizeIds("存在未完成 PQC 检验任务", incomplete),
                    "完成 PQC 组长确认或对应任务的 QA 正式让步处置后重新预检");
        }
        List<String> missingTaskIdentities = missingExpectedPqcTaskIdentities(activeOrder, tasks);
        if (!missingTaskIdentities.isEmpty()) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT, "检验结果检查",
                    "INSPECTION", MODULE_QMS, "PQC_INSPECTION_TASK", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), summarizeText("缺少预期 PQC 检验任务身份", missingTaskIdentities),
                    "按发布 QA 规程重新生成 首检、有效巡检轮次及已开启工序的末检 任务后重新预检");
        }
        List<String> missingResultEvidence = missingFormalPqcInspectionResultEvidence(activeOrder, tasks, concessionTaskIds);
        if (!missingResultEvidence.isEmpty()) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT, "检验结果检查",
                    "INSPECTION", MODULE_QMS, "PQC_INSPECTION_TASK", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()),
                    summarizeText("PQC 检验结果证据不完整", missingResultEvidence),
                    "补齐正式 PQC 提交、逐支判定、非让步任务的组长汇集和必要不合格处置依据后重新预检");
        }
        return pass(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT, "检验结果检查",
                "INSPECTION", MODULE_QMS, "PQC_INSPECTION_TASK", String.valueOf(activeOrder.getId()),
                String.valueOf(activeOrder.getId()), "PQC 检验任务身份完整，正式检验结论、逐支判定和必要处置依据完整");
    }

    @Override
    public MesOrderReleaseCompletenessCheck evaluateDeviationClosed(MesProEdhrBatchExecutionDO batch) {
        List<MesProcessPoolWorkOrderAbnormalDO> abnormalities =
                workOrderAbnormalMapper.selectListByWorkOrderId(batch.getWorkOrderId());
        List<Long> open = abnormalities.stream()
                .filter(item -> !Objects.equals(STATUS_CLOSED, item.getReportStatus()))
                .map(MesProcessPoolWorkOrderAbnormalDO::getId)
                .toList();
        if (!open.isEmpty()) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_DEVIATION_CLOSED, "偏差关闭检查",
                    "DEVIATION", MODULE_QMS, "QUALITY_ABNORMAL", String.valueOf(batch.getWorkOrderId()),
                    batch.getWorkOrderCode(), summarizeIds("存在未关闭质量异常/偏差", open),
                    "关闭质量异常或记录处置结论后重新预检");
        }
        if (abnormalities.isEmpty()) {
            return notApplicable(MesProEdhrReleaseServiceImpl.CHECK_DEVIATION_CLOSED, "偏差关闭检查",
                    "DEVIATION", MODULE_QMS, "QUALITY_ABNORMAL", String.valueOf(batch.getWorkOrderId()),
                    batch.getWorkOrderCode(), "未发现该工单质量异常/偏差记录");
        }
        return pass(MesProEdhrReleaseServiceImpl.CHECK_DEVIATION_CLOSED, "偏差关闭检查",
                "DEVIATION", MODULE_QMS, "QUALITY_ABNORMAL", String.valueOf(batch.getWorkOrderId()),
                batch.getWorkOrderCode(), "质量异常/偏差均已关闭");
    }

    @Override
    public MesOrderReleaseCompletenessCheck evaluateReworkClosed(MesProEdhrBatchExecutionDO batch) {
        MesProcessPoolActiveOrderDO activeOrder = findActiveOrder(batch);
        if (activeOrder == null) {
            return activeOrderMissing(MesProEdhrReleaseServiceImpl.CHECK_REWORK_CLOSED,
                    "返工完成检查", "REWORK", MODULE_MES, batch);
        }
        List<MesProcessPoolActiveOrderTransferTraceDO> reworkTraces = transferTraceMapper
                .selectListByActiveOrderIdAndSourceTypes(activeOrder.getId(),
                        Set.of(MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_REWORK));
        List<Long> open = reworkTraces.stream()
                .filter(trace -> !Objects.equals(STATUS_CLOSED, trace.getSourceStatus()))
                .map(MesProcessPoolActiveOrderTransferTraceDO::getId)
                .toList();
        if (!open.isEmpty()) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_REWORK_CLOSED, "返工完成检查",
                    "REWORK", MODULE_MES, "ACTIVE_ORDER_REWORK_TRACE", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), summarizeIds("存在未闭环返工追溯", open),
                    "完成返工审批和记录后重新预检");
        }
        if (reworkTraces.isEmpty()) {
            return notApplicable(MesProEdhrReleaseServiceImpl.CHECK_REWORK_CLOSED, "返工完成检查",
                    "REWORK", MODULE_MES, "ACTIVE_ORDER_REWORK_TRACE", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), "未发现返工追溯记录");
        }
        return pass(MesProEdhrReleaseServiceImpl.CHECK_REWORK_CLOSED, "返工完成检查",
                "REWORK", MODULE_MES, "ACTIVE_ORDER_REWORK_TRACE", String.valueOf(activeOrder.getId()),
                String.valueOf(activeOrder.getId()), "返工追溯均已闭环");
    }

    @Override
    public MesOrderReleaseCompletenessCheck evaluateScrapRecorded(MesProEdhrBatchExecutionDO batch) {
        MesProcessPoolActiveOrderDO activeOrder = findActiveOrder(batch);
        if (activeOrder == null) {
            return activeOrderMissing(MesProEdhrReleaseServiceImpl.CHECK_SCRAP_RECORDED,
                    "报废记录检查", "SCRAP", MODULE_MES, batch);
        }
        List<MesProcessPoolActiveOrderTransferTraceDO> scrapTraces = transferTraceMapper
                .selectListByActiveOrderIdAndSourceTypes(activeOrder.getId(),
                        Set.of(MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_SCRAP));
        List<Long> incomplete = scrapTraces.stream()
                .filter(trace -> !Objects.equals(STATUS_CLOSED, trace.getSourceStatus()))
                .map(MesProcessPoolActiveOrderTransferTraceDO::getId)
                .toList();
        if (!incomplete.isEmpty()) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_SCRAP_RECORDED, "报废记录检查",
                    "SCRAP", MODULE_MES, "ACTIVE_ORDER_SCRAP_TRACE", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), summarizeIds("存在未完成报废记录", incomplete),
                    "完成报废记录和库存追溯后重新预检");
        }
        if (scrapTraces.isEmpty()) {
            return notApplicable(MesProEdhrReleaseServiceImpl.CHECK_SCRAP_RECORDED, "报废记录检查",
                    "SCRAP", MODULE_MES, "ACTIVE_ORDER_SCRAP_TRACE", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), "未发现报废追溯记录");
        }
        return pass(MesProEdhrReleaseServiceImpl.CHECK_SCRAP_RECORDED, "报废记录检查",
                "SCRAP", MODULE_MES, "ACTIVE_ORDER_SCRAP_TRACE", String.valueOf(activeOrder.getId()),
                String.valueOf(activeOrder.getId()), "报废记录均已闭环");
    }

    @Override
    public MesOrderReleaseCompletenessCheck evaluateInventoryConsistency(MesProEdhrBatchExecutionDO batch) {
        MesProcessPoolActiveOrderDO activeOrder = findActiveOrder(batch);
        if (activeOrder == null) {
            return activeOrderMissing(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY,
                    "库存一致性检查", "INVENTORY", MODULE_WMS, batch);
        }
        List<MesProcessPoolActiveOrderTransferTraceDO> traces = transferTraceMapper
                .selectListByActiveOrderIdAndSourceTypes(activeOrder.getId(), INVENTORY_SOURCE_TYPES);
        if (CollUtil.isEmpty(traces)) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY, "库存一致性检查",
                    "INVENTORY", MODULE_WMS, "ACTIVE_ORDER_TRANSFER_TRACE", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), "未找到 activeOrderId 的调拨/发货/补退料/批次库存追溯",
                    "同步并绑定正式调拨、发货、补料、退料和批次库存来源后重新预检");
        }
        Set<String> existingSourceTypes = traces.stream()
                .map(MesProcessPoolActiveOrderTransferTraceDO::getSourceType)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        Set<String> missingSourceTypes = REQUIRED_INVENTORY_SOURCE_TYPES.stream()
                .filter(type -> !existingSourceTypes.contains(type))
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
        if (!missingSourceTypes.isEmpty()) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY, "库存一致性检查",
                    "INVENTORY", MODULE_WMS, "ACTIVE_ORDER_TRANSFER_TRACE", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), "缺少必备库存追溯来源：" + missingSourceTypes,
                    "同步并绑定正式调拨、发货和批次追溯来源后重新预检");
        }
        List<String> invalidTraceReasons = traces.stream()
                .map(this::invalidInventoryTraceReason)
                .filter(Objects::nonNull)
                .toList();
        if (!invalidTraceReasons.isEmpty()) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY, "库存一致性检查",
                    "INVENTORY", MODULE_WMS, "ACTIVE_ORDER_TRANSFER_TRACE", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), summarizeText("无效库存追溯来源", invalidTraceReasons),
                    "修正调拨/发货/补退料/批次追溯数量、来源状态和正式对象后重新预检");
        }
        List<String> duplicateSourceIdentities = duplicateInventoryTraceIdentities(traces);
        if (!duplicateSourceIdentities.isEmpty()) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY, "库存一致性检查",
                    "INVENTORY", MODULE_WMS, "ACTIVE_ORDER_TRANSFER_TRACE", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), summarizeText("存在重复库存追溯来源", duplicateSourceIdentities),
                    "按正式来源单据、来源行/明细、物料、批次和库存台账去重后重新预检");
        }
        List<Long> stockIds = traces.stream()
                .map(MesProcessPoolActiveOrderTransferTraceDO::getMaterialStockId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<MesWmMaterialStockDO> stocks = stockIds.isEmpty() ? List.of()
                : materialStockMapper.selectListByIds(stockIds);
        List<Long> inconsistentStockIds = stocks.stream()
                .filter(stock -> Boolean.TRUE.equals(stock.getFrozen())
                        || stock.getQuantity() == null
                        || stock.getQuantity().compareTo(BigDecimal.ZERO) < 0)
                .map(MesWmMaterialStockDO::getId)
                .toList();
        if (!inconsistentStockIds.isEmpty()) {
            return blocker(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY, "库存一致性检查",
                    "INVENTORY", MODULE_WMS, "MES_WM_MATERIAL_STOCK", String.valueOf(activeOrder.getId()),
                    String.valueOf(activeOrder.getId()), summarizeIds("存在冻结或负库存台账", inconsistentStockIds),
                    "修复库存台账状态和数量后重新预检");
        }
        return pass(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY, "库存一致性检查",
                "INVENTORY", MODULE_WMS, "ACTIVE_ORDER_TRANSFER_TRACE", String.valueOf(activeOrder.getId()),
                String.valueOf(activeOrder.getId()), "调拨/发货/补退料/批次库存追溯来源已接入");
    }

    private MesProcessPoolActiveOrderDO requireActiveOrder(MesProEdhrBatchExecutionDO batch, String checkCode,
                                                           String checkName, String checkCategory, String module) {
        return findActiveOrder(batch);
    }

    private MesProcessPoolActiveOrderDO findActiveOrder(MesProEdhrBatchExecutionDO batch) {
        if (batch.getWorkOrderId() == null || batch.getRouteId() == null || batch.getRouteVersionId() == null) {
            return null;
        }
        return activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId());
    }

    @Override
    public MesPqcQaRuleData loadPqcQaRuleData(Collection<MesProcessPoolActiveOrderDO> activeOrders) {
        Set<Long> versionIds = new LinkedHashSet<>();
        for (MesProcessPoolActiveOrderDO activeOrder : activeOrders) {
            try {
                versionIds.addAll(cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcQaSources
                        .requireVersionIds(activeOrder));
            } catch (ServiceException ex) {
                if (Objects.equals(ex.getCode(),
                        cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_REQUIRED.getCode())
                        || Objects.equals(ex.getCode(),
                        cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID.getCode())) {
                    continue;
                }
                throw ex;
            }
        }
        if (versionIds.isEmpty()) {
            return new MesPqcQaRuleData(Map.of(), Map.of(), Map.of());
        }

        Map<Long, MesQaInspectionRegulationVersionDO> versionsById = regulationVersionMapper
                .selectBatchIds(versionIds).stream()
                .collect(Collectors.toMap(MesQaInspectionRegulationVersionDO::getId, version -> version));
        Map<Long, List<cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO>>
                processesByVersionId = qaProcessMapper.selectListByVersionIds(versionIds).stream()
                .collect(Collectors.groupingBy(
                        cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO
                                ::getRegulationVersionId,
                        LinkedHashMap::new, Collectors.toList()));
        Map<Long, List<cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO>>
                itemsByVersionId = qaItemMapper.selectListByVersionIds(versionIds).stream()
                .collect(Collectors.groupingBy(
                        cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO
                                ::getRegulationVersionId,
                        LinkedHashMap::new, Collectors.toList()));
        return new MesPqcQaRuleData(versionsById, processesByVersionId, itemsByVersionId);
    }

    @Override
    public List<String> missingExpectedPqcTaskIdentities(MesProcessPoolActiveOrderDO activeOrder,
                                                          List<MesPqcInspectionTaskDO> tasks) {
        List<String> identityIssues = invalidOrDuplicatePqcTaskIdentities(activeOrder, tasks);
        if (!identityIssues.isEmpty()) return identityIssues;
        return missingExpectedPqcTaskIdentities(activeOrder, tasks, loadPqcQaRuleData(List.of(activeOrder)));
    }

    @Override
    public List<String> missingExpectedPqcTaskIdentities(MesProcessPoolActiveOrderDO activeOrder,
                                                          List<MesPqcInspectionTaskDO> tasks,
                                                          MesPqcQaRuleData ruleData) {
        List<String> missing = new ArrayList<>(invalidOrDuplicatePqcTaskIdentities(activeOrder, tasks));
        if (!missing.isEmpty()) return missing;
        if (tasks.stream().anyMatch(task -> task.getInspectionGroupNo() > 1)) {
            // Existing signed records keep their original group boundaries for release checks.
            Map<Integer, List<MesPqcInspectionTaskDO>> tasksByGroup = tasks.stream()
                    .collect(Collectors.groupingBy(MesPqcInspectionTaskDO::getInspectionGroupNo,
                            LinkedHashMap::new, Collectors.toList()));
            tasksByGroup.forEach((groupNo, groupTasks) ->
                    missingExpectedPqcTaskIdentitiesForGroup(activeOrder, groupTasks, ruleData).forEach(reason ->
                            missing.add("inspectionGroupNo=" + groupNo + " " + reason)));
            return missing;
        }
        return missingExpectedInitialPqcTaskIdentities(activeOrder, tasks, ruleData);
    }

    private List<String> missingExpectedInitialPqcTaskIdentities(MesProcessPoolActiveOrderDO activeOrder,
                                                                           List<MesPqcInspectionTaskDO> tasks,
                                                                           MesPqcQaRuleData ruleData) {
        List<String> missing = new ArrayList<>();
        if (activeOrder.getQaRegulationVersionId() == null) {
            return List.of("活跃订单缺少冻结QA规程版本");
        }
        Set<Long> versions = new LinkedHashSet<>(
                cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcQaSources.requireVersionIds(activeOrder));
        Map<String, cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionRulePlan.Stage> expectedStages =
                new LinkedHashMap<>();
        Map<String, Set<String>> expectedItemsByStage = new LinkedHashMap<>();
        Set<String> requiredProcesses = new LinkedHashSet<>();
        for (Long versionId : versions) {
            var version = ruleData.versionsById().get(versionId);
            List<cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionRulePlan.Stage> stages;
            try {
                stages = cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionRulePlan.require(version);
            } catch (IllegalArgumentException ex) {
                missing.add("regulationVersionId=" + versionId + " " + ex.getMessage());
                continue;
            }
            var processes = ruleData.processesByVersionId().getOrDefault(versionId, List.of());
            var items = ruleData.itemsByVersionId().getOrDefault(versionId, List.of());
            if (CollUtil.isEmpty(processes) || CollUtil.isEmpty(items)) {
                missing.add("regulationVersionId=" + versionId + " 冻结QA工序或检验项目缺失");
                continue;
            }
            for (var process : processes) {
                for (var stage : stages) {
                    if (!stage.required()) continue;
                    Set<String> stageItems = items.stream().filter(item ->
                                    Objects.equals(process.getId(), item.getQaProcessId())
                                            && Objects.equals(stage.inspectionType(),
                                            cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionRulePlan.normalizeType(item.getInspectionType())))
                            .map(item -> item.getItemCode().trim()).collect(Collectors.toCollection(LinkedHashSet::new));
                    if (stageItems.isEmpty()) continue;
                    String identity = pqcStageIdentity(versionId, process.getId(), stage.ruleKey());
                    expectedStages.put(identity, stage);
                    expectedItemsByStage.put(identity, stageItems);
                    if (!"FINAL".equals(stage.inspectionType())) {
                        requiredProcesses.add(pqcProcessIdentity(versionId, process.getId()));
                    }
                }
            }
        }

        Map<String, Map<LocalDate, Long>> dailyQuantities = new LinkedHashMap<>();
        Set<LocalDate> initialDates = new LinkedHashSet<>();
        Map<String, Set<LocalDate>> datesByProcess = new LinkedHashMap<>();
        Map<LocalDate, Set<String>> firstProcessesByDate = new LinkedHashMap<>();
        Map<LocalDate, Map<Integer, Set<String>>> patrolProcessesByDateAndRound = new LinkedHashMap<>();
        Map<String, List<MesPqcInspectionTaskDO>> finalTasksByStage = new LinkedHashMap<>();
        record StageOccurrence(String stage, LocalDate businessDate, int roundNo) {}
        Map<StageOccurrence, Set<String>> itemsByStageOccurrence = new LinkedHashMap<>();
        for (MesPqcInspectionTaskDO task : tasks) {
            String identity = pqcStageIdentity(task.currentRegulationVersionId(), task.currentQaProcessId(), task.getInspectionRuleKey());
            var expectedStage = expectedStages.get(identity);
            if (expectedStage == null) {
                missing.add(fullPqcTaskIdentity(task) + " 不属于冻结QA阶段任务集合");
                continue;
            }
            if (!Objects.equals(expectedStage.inspectionType(), task.getInspectionType())
                    || !Objects.equals(expectedStage.shiftCode(), task.getShiftCode())
                    || !Objects.equals(activeOrder.getId(), task.getActiveOrderId())
                    || !Objects.equals(activeOrder.getWorkOrderId(), task.getWorkOrderId())) {
                missing.add(fullPqcTaskIdentity(task) + " 与冻结QA阶段身份不一致");
                continue;
            }
            Map<String, Integer> taskItemPlan = requirePqcTaskItemPlan(task);
            boolean finalInspection = "FINAL".equals(expectedStage.inspectionType());
            if (!finalInspection) {
                String process = pqcProcessIdentity(task.currentRegulationVersionId(), task.currentQaProcessId());
                datesByProcess.computeIfAbsent(process, ignored -> new LinkedHashSet<>()).add(task.getBusinessDate());
                if (task.getDailyProductionQuantity() == null) {
                    initialDates.add(task.getBusinessDate());
                } else {
                    Long total = dailyQuantities.computeIfAbsent(process, ignored -> new LinkedHashMap<>())
                            .putIfAbsent(task.getBusinessDate(), task.getDailyProductionQuantity());
                    if (task.getDailyProductionQuantity() <= 0 || total != null && !total.equals(task.getDailyProductionQuantity())) {
                        missing.add(fullPqcTaskIdentity(task) + " 当天生产数量无效或不一致");
                    }
                }
            }
            var occurrence = new StageOccurrence(identity, finalInspection ? null : task.getBusinessDate(), task.getRoundNo());
            Set<String> coveredItems = itemsByStageOccurrence.computeIfAbsent(occurrence, ignored ->
                    new LinkedHashSet<>());
            for (String itemCode : taskItemPlan.keySet()) {
                if (!coveredItems.add(itemCode)) {
                    missing.add(fullPqcTaskIdentity(task) + " 同一检验阶段重复创建项目任务：" + itemCode);
                }
            }
            switch (expectedStage.inspectionType()) {
                case "FIRST" -> {
                    if (!Objects.equals(PQC_DEFAULT_ROUND_NO, task.getRoundNo())) {
                        missing.add(fullPqcTaskIdentity(task) + " 首检轮次必须为1");
                    } else {
                        firstProcessesByDate.computeIfAbsent(task.getBusinessDate(), ignored -> new LinkedHashSet<>())
                                .add(pqcProcessIdentity(task.currentRegulationVersionId(), task.currentQaProcessId()));
                    }
                }
                case "PATROL" -> {
                    if (task.getRoundNo() == null || task.getRoundNo() <= 0) {
                        missing.add(fullPqcTaskIdentity(task) + " 巡检轮次无效");
                    } else {
                        patrolProcessesByDateAndRound
                                .computeIfAbsent(task.getBusinessDate(), ignored -> new LinkedHashMap<>())
                                .computeIfAbsent(task.getRoundNo(), ignored -> new LinkedHashSet<>())
                                .add(pqcProcessIdentity(task.currentRegulationVersionId(), task.currentQaProcessId()));
                    }
                }
                case "FINAL" -> finalTasksByStage.computeIfAbsent(identity, ignored -> new ArrayList<>()).add(task);
                default -> missing.add(fullPqcTaskIdentity(task) + " 检验阶段无效");
            }
        }

        for (var entry : itemsByStageOccurrence.entrySet()) {
            var occurrence = entry.getKey();
            Set<String> expectedItems = expectedItemsByStage.get(occurrence.stage());
            if (!entry.getValue().equals(expectedItems)) {
                missing.add(occurrence + " 检验项目覆盖不完整，expected=" + expectedItems + ", actual=" + entry.getValue());
            }
        }
        // 以加入时冻结的规程为准，不能因为整道工序的任务缺失就将其从应检范围移除。
        Set<LocalDate> dates = new LinkedHashSet<>(firstProcessesByDate.keySet());
        dates.addAll(patrolProcessesByDateAndRound.keySet());
        if (dates.isEmpty() && !requiredProcesses.isEmpty()) {
            missing.add("缺少加入活跃订单时生成的首检或巡检任务");
        }
        // 各工序独立分日。未分日的工序保持初始批次检查，不能给其他工序追加应检日期。
        for (String process : requiredProcesses) {
            Set<LocalDate> expectedDates = dailyQuantities.containsKey(process)
                    ? datesByProcess.get(process) : initialDates;
            if (!dates.isEmpty() && expectedDates.isEmpty()) missing.add(process + " 缺少首检或巡检任务");
            for (LocalDate date : expectedDates) {
                Set<String> first = firstProcessesByDate.getOrDefault(date, Set.of());
                var patrolRounds = patrolProcessesByDateAndRound.getOrDefault(date, Map.of());
                int maxRound = patrolRounds.keySet().stream().mapToInt(Integer::intValue).max().orElse(1);
                if (expectedStages.containsKey(process + "|FIRST") && !first.contains(process)) {
                    missing.add("businessDate=" + date + ", " + process + " 缺少当天首检任务");
                }
                if (!expectedStages.containsKey(process + "|PATROL")) continue;
                for (int round = 1; round <= maxRound; round++) {
                    if (!patrolRounds.getOrDefault(round, Set.of()).contains(process)) {
                        missing.add("businessDate=" + date + ", roundNo=" + round + ", " + process + " 缺少该轮巡检任务");
                    }
                }
            }
        }

        for (var entry : expectedStages.entrySet()) {
            if (!Objects.equals("FINAL", entry.getValue().inspectionType())) continue;
            List<MesPqcInspectionTaskDO> finalTasks = finalTasksByStage.getOrDefault(entry.getKey(), List.of());
            if (finalTasks.isEmpty()) {
                missing.add(entry.getKey() + " 缺少整单末检任务");
            }
            for (MesPqcInspectionTaskDO finalTask : finalTasks) {
                if (!Objects.equals(PQC_DEFAULT_ROUND_NO, finalTask.getRoundNo())) {
                    missing.add(fullPqcTaskIdentity(finalTask) + " 末检轮次必须为1");
                }
            }
        }
        return missing;
    }

    private String pqcStageIdentity(Long versionId, Long processId, String ruleKey) {
        return versionId + "|" + processId + "|" + ruleKey;
    }

    private String pqcProcessIdentity(Long versionId, Long processId) {
        return versionId + "|" + processId;
    }

    private List<String> missingExpectedPqcTaskIdentitiesForGroup(MesProcessPoolActiveOrderDO activeOrder,
                                                                List<MesPqcInspectionTaskDO> tasks,
                                                                MesPqcQaRuleData ruleData) {
        List<String> missing = new ArrayList<>();
        if (activeOrder.getQaRegulationVersionId() == null) {
            return List.of("活跃订单缺少冻结QA规程版本");
        }
        Set<Long> versions = new LinkedHashSet<>(
                cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcQaSources.requireVersionIds(activeOrder));
        Set<String> expected = new LinkedHashSet<>();
        for (Long versionId : versions) {
            var version = ruleData.versionsById().get(versionId);
            List<cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionRulePlan.Stage> stages;
            try {
                stages = cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionRulePlan.require(version);
            } catch (IllegalArgumentException ex) {
                missing.add("regulationVersionId=" + versionId + " " + ex.getMessage());
                continue;
            }
            var processes = ruleData.processesByVersionId().getOrDefault(versionId, List.of());
            var items = ruleData.itemsByVersionId().getOrDefault(versionId, List.of());
            if (CollUtil.isEmpty(processes) || CollUtil.isEmpty(items)) {
                missing.add("regulationVersionId=" + versionId + " 冻结QA工序或检验项目缺失");
                continue;
            }
            for (var process : processes) {
                for (var stage : stages) {
                    if (!stage.required() || items.stream().noneMatch(item ->
                            Objects.equals(process.getId(), item.getQaProcessId())
                            && Objects.equals(stage.inspectionType(),
                            cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionRulePlan.normalizeType(item.getInspectionType())))) {
                        continue;
                    }
                    String identity = versionId + "|" + process.getId() + "|" + stage.ruleKey();
                    expected.add(identity);
                    var matches = tasks.stream().filter(task -> Objects.equals(versionId, task.currentRegulationVersionId())
                            && Objects.equals(process.getId(), task.currentQaProcessId())
                            && Objects.equals(stage.ruleKey(), task.getInspectionRuleKey())
                            && Objects.equals(stage.inspectionType(), task.getInspectionType())
                            && Objects.equals(stage.shiftCode(), task.getShiftCode())
                            && (Objects.equals("PATROL", stage.inspectionType())
                                ? task.getRoundNo() != null && task.getRoundNo() > 0
                                : Objects.equals(PQC_DEFAULT_ROUND_NO, task.getRoundNo()))
                            && Objects.equals(activeOrder.getId(), task.getActiveOrderId())
                            && Objects.equals(activeOrder.getWorkOrderId(), task.getWorkOrderId())).toList();
                    if (matches.isEmpty() || ("FINAL".equals(stage.inspectionType()) && matches.size() != 1)) {
                        missing.add(identity + " 缺少整单QA阶段任务");
                    } else {
                        Set<String> expectedItems = items.stream().filter(item ->
                                Objects.equals(process.getId(), item.getQaProcessId())
                                && Objects.equals(stage.inspectionType(),
                                cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionRulePlan.normalizeType(item.getInspectionType())))
                                .map(item -> item.getItemCode().trim()).collect(Collectors.toSet());
                        for (var match : matches) {
                            if (!requirePqcTaskItemPlan(match)
                                    .keySet().equals(expectedItems)) missing.add(identity + " 冻结检验项目集合不完整");
                        }
                        if (Objects.equals("PATROL", stage.inspectionType())) {
                            Set<Integer> actualRounds = matches.stream().map(MesPqcInspectionTaskDO::getRoundNo).collect(Collectors.toSet());
                            Set<Integer> orderRounds = tasks.stream().filter(task -> "PATROL".equals(task.getInspectionType()))
                                    .map(MesPqcInspectionTaskDO::getRoundNo).collect(Collectors.toSet());
                            if (matches.size() != actualRounds.size() || !actualRounds.equals(orderRounds)) {
                                missing.add(identity + " 巡检轮次工序覆盖不完整或重复");
                            }
                        }
                    }
                }
            }
        }
        for (var task : tasks) {
            if (!expected.contains(task.currentRegulationVersionId() + "|" + task.currentQaProcessId() + "|" + task.getInspectionRuleKey())) {
                missing.add(fullPqcTaskIdentity(task) + " 不属于冻结QA阶段任务集合");
            }
        }
        return missing;
    }

    private List<String> invalidOrDuplicatePqcTaskIdentities(MesProcessPoolActiveOrderDO activeOrder,
                                                              List<MesPqcInspectionTaskDO> tasks) {
        List<String> invalid = new ArrayList<>();
        Map<String, Long> countsByIdentity = new LinkedHashMap<>();
        for (MesPqcInspectionTaskDO task : tasks) {
            String invalidReason = invalidPqcTaskIdentityReason(activeOrder, task);
            if (invalidReason != null) {
                invalid.add(invalidReason);
                continue;
            }
            String identity = task.getInspectionGroupNo() > 1
                    ? fullPqcTaskIdentity(task) : pqcTaskUniquenessIdentity(task);
            countsByIdentity.merge(identity, 1L, Long::sum);
        }
        countsByIdentity.entrySet().stream()
                .filter(entry -> entry.getValue() > 1)
                .map(entry -> entry.getKey() + " 存在重复任务")
                .forEach(invalid::add);
        return invalid;
    }

    private String invalidPqcTaskIdentityReason(MesProcessPoolActiveOrderDO activeOrder,
                                                MesPqcInspectionTaskDO task) {
        if (task == null || task.getId() == null || task.getActiveOrderId() == null
                || task.getInspectionGroupNo() == null || task.getInspectionGroupNo() < 1
                || task.getRouteProcessId() != null || task.getProcessId() != null
                || task.currentRegulationVersionId() == null || task.currentQaProcessId() == null
                || StrUtil.isBlank(task.getInspectionRuleKey())
                || StrUtil.isBlank(task.getInspectionType()) || task.getBusinessDate() == null
                || StrUtil.isBlank(task.getShiftCode()) || task.getRoundNo() == null) {
            return "taskId=" + (task == null ? null : task.getId()) + " PQC 任务真实身份字段不完整";
        }
        try {
            var plan = requirePqcTaskItemPlan(task);
            if (StrUtil.isNotBlank(task.getQaItemCode()) && !plan.keySet().equals(Set.of(task.getQaItemCode()))) {
                return "taskId=" + task.getId() + " 检验项目编码与冻结抽样计划不一致";
            }
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return "taskId=" + task.getId() + " " + ex.getMessage();
        }
        return null;
    }

    private List<String> missingFormalPqcInspectionResultEvidence(MesProcessPoolActiveOrderDO activeOrder,
                                                                   List<MesPqcInspectionTaskDO> tasks,
                                                                   Set<Long> concessionTaskIds) {
        List<String> missing = new ArrayList<>();
        for (MesPqcInspectionTaskDO task : tasks) {
            String taskText = fullPqcTaskIdentity(task);
            if (task.getSubmittedEventId() == null) {
                missing.add(taskText + " 缺少正式提交事件");
                continue;
            }
            MesProProcessPoolPqcRecordDO record = pqcRecordMapper.selectByEventId(task.getSubmittedEventId());
            if (!validPqcRecord(task, record)) {
                missing.add(taskText + " 缺少正式提交事件或检验结论记录");
                continue;
            }
            List<MesPqcInspectionPieceDetailDO> pieceDetails = pqcPieceDetailMapper.selectListByTaskId(task.getId());
            String pieceDetailReason = invalidPieceDetailsReason(activeOrder, task, pieceDetails);
            if (pieceDetailReason != null) {
                missing.add(taskText + " " + pieceDetailReason);
                continue;
            }
            // 正式让步已核实任务级 QA 处置，不要求组长汇集，也不改变原始检验结论。
            boolean conceded = MesPqcInspectionProgress.isConceded(task, concessionTaskIds);
            if (!conceded) {
                List<MesPqcProcessInspectionAggregateDetailDO> aggregateDetails =
                        aggregateDetailMapper.selectListByEventId(task.getSubmittedEventId());
                String aggregateReason = invalidAggregateDetailsReason(task, record, pieceDetails, aggregateDetails);
                if (aggregateReason != null) {
                    missing.add(taskText + " " + aggregateReason);
                    continue;
                }
            }
            FormalScrapQuantityEvidence scrapQuantityEvidence = formalScrapQuantityEvidence(task, record);
            if (scrapQuantityEvidence.invalidReason() != null) {
                missing.add(taskText + " " + scrapQuantityEvidence.invalidReason());
                continue;
            }
            String expectedResult = expectedInspectionResult(pieceDetails);
            if (!Objects.equals(expectedResult, record.getInspectionResult())) {
                missing.add(taskText + " 检验结论与逐支判定不一致，expected=" + expectedResult
                        + ", actual=" + record.getInspectionResult());
                continue;
            }
            if (!conceded) {
                String dispositionReason = invalidNonconformanceDispositionReason(activeOrder, task);
                if (dispositionReason != null) {
                    missing.add(taskText + " " + dispositionReason);
                }
            }
        }
        return missing;
    }

    private String fullPqcTaskIdentity(MesPqcInspectionTaskDO task) {
        if (task == null) {
            return "taskId=null";
        }
        return "activeOrderId=" + task.getActiveOrderId()
                + ", inspectionGroupNo=" + task.getInspectionGroupNo()
                + ", routeProcessId=" + task.getRouteProcessId()
                + ", processId=" + task.getProcessId()
                + ", regulationVersionId=" + task.getRegulationVersionId()
                + ", qaProcessId=" + task.getQaProcessId()
                + ", qaItemCode=" + task.getQaItemCode()
                + ", inspectionRuleKey=" + task.getInspectionRuleKey()
                + ", inspectionType=" + task.getInspectionType()
                + ", businessDate=" + task.getBusinessDate()
                + ", shiftCode=" + task.getShiftCode()
                + ", roundNo=" + task.getRoundNo();
    }

    private String pqcTaskUniquenessIdentity(MesPqcInspectionTaskDO task) {
        String dailyScope = "FINAL".equals(task.getInspectionRuleKey()) ? "order" : String.valueOf(task.getBusinessDate());
        return "activeOrderId=" + task.getActiveOrderId()
                + ", regulationVersionId=" + task.getRegulationVersionId()
                + ", qaProcessId=" + task.getQaProcessId()
                + ", qaItemCode=" + task.getQaItemCode()
                + ", inspectionRuleKey=" + task.getInspectionRuleKey()
                + ", businessScope=" + dailyScope
                + ", shiftCode=" + task.getShiftCode()
                + ", roundNo=" + task.getRoundNo();
    }

    private boolean validPqcRecord(MesPqcInspectionTaskDO task, MesProProcessPoolPqcRecordDO record) {
        return task != null
                && record != null
                && record.getId() != null
                && Objects.equals(task.getSubmittedEventId(), record.getEventId())
                && Objects.equals(task.getWorkOrderId(), record.getWorkOrderId())
                && Objects.equals(task.getRouteId(), record.getRouteId())
                && Objects.equals(task.getRouteProcessId(), record.getRouteProcessId())
                && Objects.equals(task.getProcessId(), record.getProcessId())
                && Objects.equals(task.getQaProcessId(), record.getQaProcessId())
                && record.getSignatureId() != null
                && record.getSignatureUserId() != null
                && record.getServerSubmitTime() != null
                && StrUtil.isNotBlank(record.getRawPayload())
                && isPqcInspectionResult(record.getInspectionResult());
    }

    private String invalidPieceDetailsReason(MesProcessPoolActiveOrderDO activeOrder,
                                             MesPqcInspectionTaskDO task,
                                             List<MesPqcInspectionPieceDetailDO> pieceDetails) {
        if (task.getActualInspectionQuantity() == null || task.getActualInspectionQuantity() <= 0) {
            return "实际检验数量无效";
        }
        if (CollUtil.isEmpty(pieceDetails)) {
            return "缺少逐支判定明细";
        }
        Map<String, Integer> plan = requirePqcTaskItemPlan(task);
        Set<String> actualItems = pieceDetails.stream().map(MesPqcInspectionPieceDetailDO::getItemCode).collect(Collectors.toSet());
        var actualQuantities = pieceDetails.stream().collect(Collectors.groupingBy(
                MesPqcInspectionPieceDetailDO::getItemCode, Collectors.summingInt(detail -> 1)));
        if (!plan.keySet().equals(actualItems) || !cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan
                .matchesActualQuantities(task, actualQuantities, task.getActualInspectionQuantity(), plan)) {
            return "逐支判定项目或检验数量与冻结计划不一致";
        }
        for (var entry : plan.entrySet()) {
            var samples = pieceDetails.stream().filter(detail -> Objects.equals(entry.getKey(), detail.getItemCode()))
                    .map(MesPqcInspectionPieceDetailDO::getSampleNo).toList();
            if (!cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan
                    .completeSamples(entry.getValue(), samples)) {
                return "逐支判定样本号不完整，itemCode=" + entry.getKey();
            }
        }
        Set<String> pieceKeys = new LinkedHashSet<>();
        for (MesPqcInspectionPieceDetailDO detail : pieceDetails) {
            if (detail == null
                    || detail.getId() == null
                    || !Objects.equals(task.getId(), detail.getTaskId())
                    || detail.getSampleNo() == null
                    || StrUtil.isBlank(detail.getItemCode())
                    || StrUtil.isBlank(detail.getItemName())
                    || StrUtil.isBlank(detail.getInspectionMethod())
                    || StrUtil.isBlank(detail.getStandardText())
                    || StrUtil.isBlank(detail.getResultType())
                    || StrUtil.isBlank(detail.getItemResult())
                    || StrUtil.isBlank(detail.getMeasuredValue())
                    || !Objects.equals(detail.getItemResult(), detail.getMeasuredValue())
                    || !isPqcInspectionResult(detail.getJudgement())) {
                return "逐支判定明细字段不完整或无效";
            }
            String pieceKey = detail.getSampleNo() + "|" + detail.getItemCode();
            if (!pieceKeys.add(pieceKey)) {
                return "逐支判定明细存在重复样本项目，sampleNo=" + detail.getSampleNo()
                        + ", itemCode=" + detail.getItemCode();
            }
        }
        return null;
    }

    private Map<String, Integer> requirePqcTaskItemPlan(MesPqcInspectionTaskDO task) {
        if (pqcSamplingRecalculation.usesTableOnePatrolPlan(task)) {
            pqcSamplingRecalculation.validateHistoricalSamplingEvidence(task);
        }
        return cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.require(task);
    }

    private String invalidAggregateDetailsReason(MesPqcInspectionTaskDO task, MesProProcessPoolPqcRecordDO record,
                                                 List<MesPqcInspectionPieceDetailDO> pieceDetails,
                                                 List<MesPqcProcessInspectionAggregateDetailDO> aggregateDetails) {
        if (!MesProProcessPoolPqcRecordDO.PROCESS_INSPECTION_AGGREGATION_STATUS_AGGREGATED.equals(
                record.getProcessInspectionAggregationStatus())
                || record.getProcessInspectionReviewId() == null
                || record.getProcessInspectionAggregatedAt() == null) {
            return "缺少 PQC 组长正式聚合记录";
        }
        if (CollUtil.isEmpty(aggregateDetails)) {
            return "缺少 PQC 组长聚合明细";
        }
        if (aggregateDetails.size() != pieceDetails.size()) {
            return "PQC 组长聚合明细数量与逐支明细不一致";
        }
        Map<Long, MesPqcProcessInspectionAggregateDetailDO> aggregateByPieceId = aggregateDetails.stream()
                .filter(Objects::nonNull)
                .filter(detail -> detail.getSourcePieceDetailId() != null)
                .collect(Collectors.toMap(MesPqcProcessInspectionAggregateDetailDO::getSourcePieceDetailId,
                        detail -> detail, (left, right) -> left, LinkedHashMap::new));
        if (aggregateByPieceId.size() != pieceDetails.size()) {
            return "PQC 组长聚合明细未逐支关联正式明细";
        }
        for (MesPqcInspectionPieceDetailDO pieceDetail : pieceDetails) {
            MesPqcProcessInspectionAggregateDetailDO aggregateDetail = aggregateByPieceId.get(pieceDetail.getId());
            if (!aggregateDetailMatchesTask(task, record, pieceDetail, aggregateDetail)) {
                return "PQC 组长聚合明细与正式任务或逐支明细不一致";
            }
        }
        return null;
    }

    private boolean aggregateDetailMatchesTask(MesPqcInspectionTaskDO task,
                                               MesProProcessPoolPqcRecordDO record,
                                               MesPqcInspectionPieceDetailDO pieceDetail,
                                               MesPqcProcessInspectionAggregateDetailDO aggregateDetail) {
        return aggregateDetail != null
                && aggregateDetail.getId() != null
                && Objects.equals(record.getId(), aggregateDetail.getSourcePqcRecordId())
                && Objects.equals(pieceDetail.getId(), aggregateDetail.getSourcePieceDetailId())
                && Objects.equals(task.getSubmittedEventId(), aggregateDetail.getEventId())
                && Objects.equals(record.getProcessInspectionReviewId(), aggregateDetail.getReviewId())
                && Objects.equals(task.getId(), aggregateDetail.getPqcTaskId())
                && Objects.equals(task.getActiveOrderId(), aggregateDetail.getActiveOrderId())
                && Objects.equals(task.getWorkOrderId(), aggregateDetail.getWorkOrderId())
                && Objects.equals(task.getRouteId(), aggregateDetail.getRouteId())
                && Objects.equals(task.getRouteVersionId(), aggregateDetail.getRouteVersionId())
                && Objects.equals(task.getRouteProcessId(), aggregateDetail.getRouteProcessId())
                && Objects.equals(task.getProcessId(), aggregateDetail.getProcessId())
                && Objects.equals(task.getRegulationVersionId(), aggregateDetail.getRegulationVersionId())
                && Objects.equals(task.getInspectionType(), aggregateDetail.getInspectionType())
                && Objects.equals(task.getBusinessDate(), aggregateDetail.getBusinessDate())
                && Objects.equals(task.getShiftCode(), aggregateDetail.getShiftCode())
                && Objects.equals(task.getRoundNo(), aggregateDetail.getRoundNo())
                && Objects.equals(task.getActualInspectionQuantity(), aggregateDetail.getActualInspectionQuantity())
                && Objects.equals(pieceDetail.getSampleNo(), aggregateDetail.getSampleNo())
                && Objects.equals(pieceDetail.getItemCode(), aggregateDetail.getItemCode())
                && Objects.equals(pieceDetail.getItemName(), aggregateDetail.getItemName())
                && Objects.equals(pieceDetail.getInspectionMethod(), aggregateDetail.getInspectionMethod())
                && Objects.equals(pieceDetail.getStandardText(), aggregateDetail.getStandardText())
                && Objects.equals(pieceDetail.getStandardLowerLimit(), aggregateDetail.getStandardLowerLimit())
                && Objects.equals(pieceDetail.getStandardUpperLimit(), aggregateDetail.getStandardUpperLimit())
                && Objects.equals(pieceDetail.getStandardUnit(), aggregateDetail.getStandardUnit())
                && Objects.equals(pieceDetail.getStandardPrecision(), aggregateDetail.getStandardPrecision())
                && Objects.equals(pieceDetail.getResultType(), aggregateDetail.getResultType())
                && Objects.equals(pieceDetail.getItemResult(), aggregateDetail.getItemResult())
                && Objects.equals(pieceDetail.getMeasuredValue(), aggregateDetail.getMeasuredValue())
                && Objects.equals(pieceDetail.getJudgement(), aggregateDetail.getJudgement())
                && Objects.equals(record.getProcessInspectionAggregatedAt(), aggregateDetail.getAggregatedAt());
    }

    private FormalScrapQuantityEvidence formalScrapQuantityEvidence(MesPqcInspectionTaskDO task,
                                                                    MesProProcessPoolPqcRecordDO record) {
        JSONObject payload;
        try {
            payload = JSON.parseObject(record.getRawPayload());
        } catch (JSONException ex) {
            return new FormalScrapQuantityEvidence(null, "正式 PQC payload 无法解析 scrapQuantity");
        }
        if (payload == null || !payload.containsKey("scrapQuantity")) {
            return new FormalScrapQuantityEvidence(null, "正式 PQC payload 缺少 scrapQuantity");
        }
        Object rawScrapQuantity = payload.get("scrapQuantity");
        if (!(rawScrapQuantity instanceof Number)) {
            return new FormalScrapQuantityEvidence(null, "正式 PQC payload 的 scrapQuantity 不是数字");
        }
        int scrapQuantity;
        try {
            scrapQuantity = new BigDecimal(rawScrapQuantity.toString()).intValueExact();
        } catch (ArithmeticException | NumberFormatException ex) {
            return new FormalScrapQuantityEvidence(null, "正式 PQC payload 的 scrapQuantity 不是整数");
        }
        if (scrapQuantity < 0 || scrapQuantity > task.getActualInspectionQuantity()) {
            return new FormalScrapQuantityEvidence(null,
                    "正式 PQC payload 的 scrapQuantity 超出实际检验数量，scrapQuantity=" + scrapQuantity
                            + ", actualInspectionQuantity=" + task.getActualInspectionQuantity());
        }
        return new FormalScrapQuantityEvidence(scrapQuantity, null);
    }

    private String expectedInspectionResult(List<MesPqcInspectionPieceDetailDO> pieceDetails) {
        return pieceDetails.stream()
                .anyMatch(detail -> MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE.equals(
                        detail.getJudgement()))
                ? MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE
                : MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS;
    }

    private String invalidNonconformanceDispositionReason(MesProcessPoolActiveOrderDO activeOrder,
                                                          MesPqcInspectionTaskDO task) {
        MesProEdhrNonconformanceReviewDO review = nonconformanceReviewMapper.selectLatestBySource(
                MesProEdhrNonconformanceReviewService.SOURCE_TYPE_PQC_SUBMISSION, task.getSubmittedEventId());
        if (review == null) {
            return null;
        }
        if (!MesProEdhrNonconformanceReviewService.STATUS_CLOSED.equals(review.getReviewStatus())
                || review.getDisposition() == null
                || !ACCEPTED_NONCONFORMANCE_DISPOSITIONS.contains(review.getDisposition())
                || StrUtil.hasBlank(review.getReviewOpinion(), review.getQaSignature())
                || review.getQaUserId() == null
                || review.getClosedAt() == null) {
            return "人工不合格评审状态或处置证据未闭环";
        }
        if (!MesProEdhrNonconformanceReviewService.DISPOSITION_CONCESSION_RELEASE.equals(review.getDisposition())) {
            return "人工不合格评审已选择返工或作废，原周期不得正常放行";
        }
        if (StrUtil.isBlank(review.getReviewMaterialUrl())
                && !MesPqcConcessionProgressResolver.isValidConcession(activeOrder, task, review)) {
            return "人工不合格评审状态或处置证据未闭环";
        }
        return null;
    }

    private boolean isPqcInspectionResult(String result) {
        return result != null && PQC_INSPECTION_RESULTS.contains(result);
    }

    private List<String> duplicateInventoryTraceIdentities(List<MesProcessPoolActiveOrderTransferTraceDO> traces) {
        Map<String, Long> countsByIdentity = new LinkedHashMap<>();
        for (MesProcessPoolActiveOrderTransferTraceDO trace : traces) {
            countsByIdentity.merge(inventoryTraceIdentity(trace), 1L, Long::sum);
        }
        return countsByIdentity.entrySet().stream()
                .filter(entry -> entry.getValue() != null && entry.getValue() > 1)
                .map(Map.Entry::getKey)
                .toList();
    }

    private String inventoryTraceIdentity(MesProcessPoolActiveOrderTransferTraceDO trace) {
        return "sourceType=" + trace.getSourceType()
                + ", direction=" + trace.getDirection()
                + ", sourceObjectType=" + trace.getSourceObjectType()
                + ", sourceObjectId=" + trace.getSourceObjectId()
                + ", transferId=" + trace.getTransferId()
                + ", transferLineId=" + trace.getTransferLineId()
                + ", transferDetailId=" + trace.getTransferDetailId()
                + ", materialStockId=" + trace.getMaterialStockId()
                + ", itemId=" + trace.getItemId()
                + ", batchId=" + trace.getBatchId();
    }

    private record FormalScrapQuantityEvidence(Integer scrapQuantity, String invalidReason) {
    }

    private String invalidInventoryTraceReason(MesProcessPoolActiveOrderTransferTraceDO trace) {
        if (trace == null) {
            return "trace=null：正式追溯行缺失";
        }
        String traceLabel = "traceId=" + trace.getId() + ", sourceType=" + trace.getSourceType();
        if (StrUtil.isBlank(trace.getSourceType()) || StrUtil.isBlank(trace.getDirection())) {
            return traceLabel + "：来源类型或方向为空";
        }
        if ("ERP_PRODUCTION_PICK_LIST_ITEM".equals(trace.getSourceObjectType()) || "MES_MANUAL_PICK_ITEM".equals(trace.getSourceObjectType())) {
            return invalidFormalPickListTraceReason(trace);
        }
        if (trace.getQuantity() == null || trace.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            return traceLabel + "：数量为空或非正";
        }
        if (trace.getMaterialStockId() == null || trace.getBatchId() == null || trace.getItemId() == null
                || StrUtil.isBlank(trace.getSourceObjectId()) || StrUtil.isBlank(trace.getSourceObjectType())
                || StrUtil.isBlank(trace.getSourceObjectCode())) {
            return traceLabel + "：正式库存/批次/来源对象不完整";
        }
        if (MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_TRANSFER.equals(trace.getSourceType())
                && (trace.getTransferId() == null || trace.getTransferLineId() == null
                || trace.getTransferDetailId() == null)) {
            return traceLabel + "：正式调拨单据/行/明细身份不完整";
        }
        if (MOVEMENT_SOURCE_TYPES_REQUIRING_CLOSED_STATUS.contains(trace.getSourceType())
                && !CLOSED_SOURCE_STATUSES.contains(trace.getSourceStatus())) {
            return traceLabel + "：来源状态未闭环，sourceStatus=" + trace.getSourceStatus();
        }
        return null;
    }

    private String invalidFormalPickListTraceReason(MesProcessPoolActiveOrderTransferTraceDO trace) {
        String reason = "traceId=" + trace.getId() + "：金蝶领料追溯的单据、物料、批号、仓库或冻结来源不完整";
        final JSONObject snapshot;
        final ErpKingdeeProductionPickListDO header;
        final ErpKingdeeProductionPickListItemDO item;
        try {
            snapshot = JSON.parseObject(trace.getSourceSnapshotJson());
            if (snapshot == null) {
                return reason;
            }
            header = snapshot.getObject("pickList", ErpKingdeeProductionPickListDO.class);
            item = snapshot.getObject("pickListItem", ErpKingdeeProductionPickListItemDO.class);
        } catch (JSONException | IllegalArgumentException ex) {
            return reason + "：来源快照无法解析";
        }
        if (header == null || item == null || header.getId() == null || item.getId() == null
                || StrUtil.hasBlank(header.getSourceFid(), header.getSourceBillNo(), item.getSourceEntryId(),
                    item.getSourceLineKey(), item.getMaterialNumber(), item.getProductionOrderNo(),
                    snapshot.getString("sourceSnapshotHash"), snapshot.getString("currentSourceSnapshotHash"))
                || snapshot.getLong("pickListBindingId") == null
                || !Objects.equals(trace.getActiveOrderId(), snapshot.getLong("activeOrderId"))
                || !Objects.equals(trace.getWorkOrderId(), snapshot.getLong("workOrderId"))
                || !Objects.equals(trace.getRouteId(), snapshot.getLong("routeId"))
                || !Objects.equals(trace.getRouteVersionId(), snapshot.getLong("routeVersionId"))
                || !Objects.equals(trace.getSourceType(), snapshot.getString("sourceType"))
                || !Objects.equals(header.getId(), item.getProductionPickListId())
                || !Objects.equals(trace.getSourceObjectCode(), header.getSourceBillNo())
                || !Objects.equals(trace.getSourceObjectId(), item.getId().toString())
                || !("MES_MANUAL_PICK_ITEM".equals(trace.getSourceObjectType())
                    ? "MES_MANUAL_PICK".equals(header.getSourceFormId()) && "MES_MANUAL_PICK".equals(item.getSourceFormId())
                        && "MANUAL_CONFIRMED".equals(header.getDocumentStatus()) && StrUtil.isNotBlank(item.getLotNumber())
                        && item.getActualQuantity() != null && item.getActualQuantity().signum() > 0
                    : "C".equalsIgnoreCase(header.getDocumentStatus()))
                || !Objects.equals(trace.getSourceStatus(), header.getDocumentStatus())
                || !sameNullableQuantity(trace.getQuantity(), item.getActualQuantity())
                || !Objects.equals(snapshot.getString("itemSnapshotHash"),
                    MesFormalProductionPickListSourceResolver.itemSnapshotHash(item))) {
            return reason;
        }
        List<String> warnings = snapshot.getJSONArray("sourceWarnings") == null ? List.of()
                : snapshot.getJSONArray("sourceWarnings").toJavaList(String.class);
        if ((StrUtil.isBlank(item.getLotNumber()) && !warnings.contains("缺少批号"))
                || (StrUtil.isBlank(item.getWarehouseNumber()) && !warnings.contains("缺少仓库"))
                || ((item.getActualQuantity() == null || item.getActualQuantity().signum() <= 0)
                    && !warnings.contains("实发数量为空或非正"))
                || (!Objects.equals(snapshot.getString("sourceSnapshotHash"), snapshot.getString("currentSourceSnapshotHash"))
                    && !warnings.contains("领料单已变更，保留原冻结记录"))) {
            return reason + "：缺少对应的领料提示记录";
        }
        boolean batchTrace = MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_BATCH_TRACE.equals(trace.getSourceType());
        if (!REQUIRED_INVENTORY_SOURCE_TYPES.contains(trace.getSourceType())
                || !Objects.equals(trace.getDirection(), batchTrace ? "TRACE" : "OUT")) {
            return reason + "：来源类型或方向不符";
        }
        return null;
    }

    private static boolean sameNullableQuantity(BigDecimal left, BigDecimal right) {
        return left == null ? right == null : right != null && left.compareTo(right) == 0;
    }

    private MesOrderReleaseCompletenessCheck activeOrderMissing(String checkCode, String checkName,
                                                                String category, String module,
                                                                MesProEdhrBatchExecutionDO batch) {
        return blocker(checkCode, checkName, category, module, "ACTIVE_ORDER",
                String.valueOf(batch.getWorkOrderId()), batch.getWorkOrderCode(),
                "当前批次缺少可追溯的统一 activeOrderId 来源",
                "先把生产订单加入统一活跃订单并完成对应来源绑定");
    }

    private String summarizeIds(String prefix, Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return prefix + "：[]";
        }
        List<Long> sample = ids.stream().limit(12).toList();
        if (ids.size() <= sample.size()) {
            return prefix + "：" + sample;
        }
        return prefix + "：共 " + ids.size() + " 个，示例 " + sample;
    }

    private String summarizeText(String prefix, List<String> items) {
        if (CollUtil.isEmpty(items)) {
            return prefix + "：[]";
        }
        List<String> sample = items.stream().limit(12).toList();
        if (items.size() <= sample.size()) {
            return prefix + "：" + sample;
        }
        return prefix + "：共 " + items.size() + " 个，示例 " + sample;
    }

    private MesOrderReleaseCompletenessCheck pass(String checkCode, String checkName, String category, String module,
                                                  String sourceObjectType, String sourceObjectId,
                                                 String sourceObjectCode, String reason) {
        return new MesOrderReleaseCompletenessCheck(checkCode, checkName, category, RESULT_PASS, SEVERITY_INFO, module,
                sourceObjectType, sourceObjectId, sourceObjectCode, reason, "无需处理");
    }

    private MesOrderReleaseCompletenessCheck notApplicable(String checkCode, String checkName, String category,
                                                          String module, String sourceObjectType,
                                                          String sourceObjectId, String sourceObjectCode,
                                                          String reason) {
        return new MesOrderReleaseCompletenessCheck(checkCode, checkName, category, RESULT_NOT_APPLICABLE,
                SEVERITY_INFO, module, sourceObjectType, sourceObjectId, sourceObjectCode, reason, "无需处理");
    }

    private MesOrderReleaseCompletenessCheck blocker(String checkCode, String checkName, String category, String module,
                                                    String sourceObjectType, String sourceObjectId,
                                                    String sourceObjectCode, String reason, String suggestion) {
        return new MesOrderReleaseCompletenessCheck(checkCode, checkName, category, RESULT_BLOCKER, SEVERITY_BLOCKER,
                module, sourceObjectType, sourceObjectId, sourceObjectCode, reason, suggestion);
    }
}
