package cn.iocoder.yudao.module.mes.service.pro.workorder;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.pojo.QuickFilter;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderEditReqVO;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderTemporaryFreezeStatusRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemBatchConfigDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.schedule.MesProScheduleCalendarRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.task.MesProTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.schedule.MesProScheduleCalendarRuleMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.schedule.MesProScheduleIssueMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.schedule.MesProTaskDependencyMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.schedule.MesProTaskScheduleExtMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.task.MesProTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProTaskStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.BarcodeBizTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemBatchConfigService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseUpstreamClosureCommand;
import cn.iocoder.yudao.module.mes.service.pro.task.MesProTaskService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationOrderChangeService;
import cn.iocoder.yudao.module.mes.service.wm.barcode.MesWmBarcodeService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;

/**
 * MES 生产工单 Service 实现类
 *
 * @author 瑛泰源码
 */
@lombok.extern.slf4j.Slf4j
@Service
@Validated
public class MesProWorkOrderServiceImpl implements MesProWorkOrderService {

    @Resource
    private MesProWorkOrderMapper workOrderMapper;
    @Resource
    private DataSyncEditHistoryService historyService;
    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderErpCleanupMapper cleanupMapper;
    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderDeleteGuardMapper deleteGuardMapper;

    @Resource
    private MesProWorkOrderBomService workOrderBomService;
    @Resource
    private MesMdItemService itemService;
    @Resource
    private MesMdItemMapper itemMapper;
    @Resource
    private MesMdItemBatchConfigService itemBatchConfigService;
    @Resource
    private MesWmBarcodeService barcodeService;
    @Resource
    private MesProTaskService taskService;
    @Resource
    private MesProRouteMapper routeMapper;
    @Resource
    private MesProRouteProductMapper routeProductMapper;
    @Resource
    private MesProTaskMapper taskMapper;
    @Resource
    private MesProTaskScheduleExtMapper taskScheduleExtMapper;
    @Resource
    private MesProTaskDependencyMapper taskDependencyMapper;
    @Resource
    private MesProScheduleIssueMapper scheduleIssueMapper;
    @Resource
    private MesProScheduleCalendarRuleMapper scheduleCalendarRuleMapper;
    @Resource
    private MesReportAllocationOrderChangeService reportAllocationOrderChangeService;
    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService handoffService;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService releaseStateService;
    @Resource
    private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService gxpAuditService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createWorkOrder(MesProWorkOrderSaveReqVO createReqVO) {
        // 1. 校验数据
        validateWorkOrderSaveData(null, createReqVO);

        // 2.1 设置默认值
        if (createReqVO.getParentId() == null) {
            createReqVO.setParentId(MesProWorkOrderDO.PARENT_ID_NULL);
        }
        // 2.2 插入工单
        MesProWorkOrderDO workOrder = BeanUtils.toBean(createReqVO, MesProWorkOrderDO.class);
        workOrder.setStatus(MesProWorkOrderStatusEnum.PREPARE.getStatus());
        workOrder.setTemporaryFrozen(Boolean.FALSE);
        workOrderMapper.insert(workOrder);

        // 3. 自动生成 BOM：根据产品 BOM 生成工单 BOM
        workOrderBomService.generateWorkOrderBom(workOrder.getId(), createReqVO, false);

        // 4. 自动生成条码
        barcodeService.autoGenerateBarcode(BarcodeBizTypeEnum.WORKORDER.getValue(),
                workOrder.getId(), workOrder.getCode(), workOrder.getName());
        return workOrder.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateWorkOrder(MesProWorkOrderSaveReqVO updateReqVO) {
        gxpAuditService.acquireLedgerLock();
        // 1.1 校验存在 + 只有草稿状态才能编辑
        MesProWorkOrderDO oldWorkOrder = validateWorkOrderExistsForUpdate(updateReqVO.getId());
        if (ObjUtil.notEqual(oldWorkOrder.getStatus(), MesProWorkOrderStatusEnum.PREPARE.getStatus())) {
            throw exception(PRO_WORK_ORDER_NOT_PREPARE);
        }
        // 1.2 校验数据
        validateWorkOrderSaveData(updateReqVO.getId(), updateReqVO);

        // 2. 判断产品或数量是否变更，如果变更则重新生成 BOM（updated=true 会先清理旧数据）
        boolean productChanged = ObjUtil.notEqual(oldWorkOrder.getProductId(), updateReqVO.getProductId());
        if (productChanged && routeProductMapper.selectOrderPin(oldWorkOrder.getId()) != null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "该工单已保留原工艺，不能更换产品");
        }
        boolean quantityChanged = oldWorkOrder.getQuantity().compareTo(updateReqVO.getQuantity()) != 0;
        if (oldWorkOrder.getQuantity().compareTo(updateReqVO.getQuantity()) > 0) {
            reportAllocationOrderChangeService.reduceWorkOrderAllocations(updateReqVO.getId(),
                    updateReqVO.getQuantity(), SecurityFrameworkUtils.getLoginUserId(), "工单数量减少");
        }
        if (productChanged || quantityChanged) {
            workOrderBomService.generateWorkOrderBom(updateReqVO.getId(), updateReqVO, true);
        }

        // 3. 更新
        MesProWorkOrderDO updateObj = BeanUtils.toBean(updateReqVO, MesProWorkOrderDO.class);
        workOrderMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void editWorkOrder(MesProWorkOrderEditReqVO request) {
        MesProWorkOrderDO current = validateWorkOrderExistsForUpdate(request.getId());
        if (TenantContextHolder.getTenantId() == null
                || !Objects.equals(TenantContextHolder.getTenantId(), current.getTenantId())) {
            throw exception(PRO_WORK_ORDER_NOT_EXISTS);
        }
        Map<String, Object> before = editableWorkOrderSnapshot(current);
        boolean draft = Objects.equals(current.getStatus(), MesProWorkOrderStatusEnum.PREPARE.getStatus());
        if (!draft && ((request.isNamePresent() && !Objects.equals(request.getName(), current.getName()))
                || (request.isRequestDatePresent() && !Objects.equals(request.getRequestDate(), current.getRequestDate())))) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "非编制状态只允许修改备注，请重新打开订单");
        }
        if (request.isNamePresent() && StrUtil.isBlank(request.getName())) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("工单名称不能为空");
        }
        if (request.isRequestDatePresent() && request.getRequestDate() == null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("需求日期不能为空");
        }
        LambdaUpdateWrapper<MesProWorkOrderDO> update = new LambdaUpdateWrapper<MesProWorkOrderDO>()
                .eq(MesProWorkOrderDO::getId, current.getId());
        boolean nameChanged = request.isNamePresent() && !Objects.equals(request.getName(), current.getName());
        boolean dateChanged = request.isRequestDatePresent() && !Objects.equals(request.getRequestDate(), current.getRequestDate());
        boolean remarkChanged = request.isRemarkPresent() && !Objects.equals(request.getRemark(), current.getRemark());
        if (nameChanged) update.set(MesProWorkOrderDO::getName, request.getName());
        if (dateChanged) update.set(MesProWorkOrderDO::getRequestDate, request.getRequestDate());
        if (remarkChanged) update.set(MesProWorkOrderDO::getRemark, request.getRemark());
        if (nameChanged || dateChanged || remarkChanged) {
            if (workOrderMapper.update(null, update) != 1) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("订单修改失败");
            }
        }
        MesProWorkOrderDO saved = validateWorkOrderExists(current.getId());
        historyService.record("workorder", String.valueOf(current.getId()), before, editableWorkOrderSnapshot(saved));
    }

    private Map<String, Object> editableWorkOrderSnapshot(MesProWorkOrderDO row) {
        Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put("name", row.getName());
        snapshot.put("requestDate", row.getRequestDate());
        snapshot.put("remark", row.getRemark());
        return snapshot;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteWorkOrder(Long id) {
        // 与排产、正式生产写入共用账本锁，然后锁定订单再检查所有依赖。
        gxpAuditService.acquireLedgerLock();
        MesProWorkOrderDO workOrder = validateWorkOrderExistsForUpdate(id);
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null || !Objects.equals(tenantId, workOrder.getTenantId())) {
            throw exception(PRO_WORK_ORDER_NOT_EXISTS);
        }
        if (!Objects.equals(workOrder.getStatus(), MesProWorkOrderStatusEnum.PREPARE.getStatus())) {
            throw exception(PRO_WORK_ORDER_NOT_PREPARE);
        }
        if (Boolean.TRUE.equals(workOrder.getTemporaryFrozen())
                || nonzero(workOrder.getQuantityProduced()) || nonzero(workOrder.getQuantityScheduled())
                || workOrder.getFinishDate() != null || workOrder.getReleasedAt() != null
                || workOrder.getReleaseDecisionId() != null || workOrder.getReleasedBy() != null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "生产订单已有生产、排产、完工、放行或冻结状态，不能删除");
        }
        String reason = cleanupMapper.selectRetainReason(tenantId, id);
        if (reason == null) reason = deleteGuardMapper.selectRetainReason(tenantId, id, workOrder.getCode());
        if (reason != null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(reason);
        }
        if (routeProductMapper.selectOrderPin(id) != null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "生产订单已锁定正式工艺，不能删除");
        }
        // 仅逻辑删除订单和其自有 BOM，保留同步身份、条码及所有修改/审计历史。
        if (workOrderMapper.deleteById(id) != 1) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "生产订单删除失败，请刷新后重试");
        }
        workOrderBomService.deleteWorkOrderBomByWorkOrderId(id);
    }

    private boolean nonzero(BigDecimal value) {
        return value != null && value.signum() != 0;
    }

    @Override
    public MesProWorkOrderDO validateWorkOrderExists(Long id) {
        MesProWorkOrderDO workOrder = workOrderMapper.selectById(id);
        if (workOrder == null) {
            throw exception(PRO_WORK_ORDER_NOT_EXISTS);
        }
        return workOrder;
    }

    @Override
    public MesProWorkOrderDO validateWorkOrderExistsForUpdate(Long id) {
        MesProWorkOrderDO workOrder = workOrderMapper.selectByIdForUpdate(id);
        if (workOrder == null) {
            throw exception(PRO_WORK_ORDER_NOT_EXISTS);
        }
        return workOrder;
    }

    @Override
    public MesProWorkOrderDO getWorkOrder(Long id) {
        return workOrderMapper.selectById(id);
    }

    @Override
    public MesProWorkOrderDO getWorkOrder(String code) {
        return workOrderMapper.selectByCode(code);
    }

    @Override
    public PageResult<MesProWorkOrderDO> getWorkOrderPage(MesProWorkOrderPageReqVO pageReqVO) {
        return getWorkOrderPageByIds(pageReqVO, null);
    }

    @Override
    public PageResult<MesProWorkOrderDO> getWorkOrderPageByIds(MesProWorkOrderPageReqVO pageReqVO,
            java.util.Collection<Long> workOrderIds) {
        if (workOrderIds != null && workOrderIds.isEmpty()) {
            return new PageResult<>(java.util.Collections.emptyList(), 0L);
        }
        List<Long> productIds = resolveProductSearchIds(pageReqVO);
        QuickFilter originalQuickFilter = pageReqVO.getQuickFilter();
        if (isProductQuickFilter(originalQuickFilter)) {
            pageReqVO.setQuickFilter(null);
        }
        try {
            return workOrderIds == null ? workOrderMapper.selectPageByProductIds(pageReqVO, productIds)
                    : workOrderMapper.selectPageByProductIdsAndWorkOrderIds(pageReqVO, productIds, workOrderIds);
        } finally {
            pageReqVO.setQuickFilter(originalQuickFilter);
        }
    }

    @Override
    public List<String> getWorkOrderProductNameOptions(String keyword) {
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        List<MesMdItemDO> matchedProducts = itemMapper.selectListByNameLike(normalizedKeyword);
        if (CollUtil.isEmpty(matchedProducts)) {
            return Collections.emptyList();
        }
        Map<Long, MesMdItemDO> productMap = matchedProducts.stream()
                .collect(Collectors.toMap(MesMdItemDO::getId, item -> item, (left, right) -> left));
        Set<Long> usedProductIds = workOrderMapper.selectListByProductIds(productMap.keySet()).stream()
                .map(MesProWorkOrderDO::getProductId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return usedProductIds.stream()
                .map(productMap::get)
                .filter(ObjUtil::isNotNull)
                .map(MesMdItemDO::getName)
                .filter(name -> name != null && !name.isBlank())
                .distinct()
                .sorted(Comparator.naturalOrder())
                .toList();
    }

    private List<Long> resolveProductSearchIds(MesProWorkOrderPageReqVO pageReqVO) {
        List<Long> selectedProductIds = resolveSelectedProductIds(pageReqVO);
        List<Long> keywordProductIds = resolveKeywordProductIds(pageReqVO);
        if (selectedProductIds.isEmpty()) {
            return keywordProductIds;
        }
        if (!keywordProductIds.isEmpty()) {
            selectedProductIds.retainAll(keywordProductIds);
            return selectedProductIds.isEmpty() ? List.of(-1L) : selectedProductIds;
        }
        if (selectedProductIds.isEmpty()) {
            return Collections.emptyList();
        }
        Long firstProductId = selectedProductIds.get(0);
        boolean allSame = selectedProductIds.stream().allMatch(firstProductId::equals);
        if (!allSame) {
            return List.of(-1L);
        }
        if (pageReqVO.getProductId() == null) {
            return List.of(firstProductId);
        }
        MesMdItemDO selectedProduct = itemMapper.selectById(firstProductId);
        if (selectedProduct == null || selectedProduct.getName() == null || selectedProduct.getName().isBlank()) {
            return List.of(firstProductId);
        }
        List<Long> productIds = itemMapper.selectListByNameLike(selectedProduct.getName()).stream()
                .map(MesMdItemDO::getId)
                .collect(Collectors.toCollection(ArrayList::new));
        if (!productIds.contains(firstProductId)) {
            productIds.add(firstProductId);
        }
        return productIds;
    }

    private List<Long> resolveSelectedProductIds(MesProWorkOrderPageReqVO pageReqVO) {
        List<Long> selectedProductIds = new ArrayList<>();
        addSelectedProductId(selectedProductIds, pageReqVO.getProductId());
        addSelectedProductId(selectedProductIds, pageReqVO.getProductNameFilterId());
        addSelectedProductId(selectedProductIds, pageReqVO.getProductCodeFilterId());
        return selectedProductIds;
    }

    private List<Long> resolveKeywordProductIds(MesProWorkOrderPageReqVO pageReqVO) {
        List<Long> productNameIds = resolveNameKeywordProductIds(pageReqVO.getProductNameKeyword());
        List<Long> productCodeIds = resolveCodeKeywordProductIds(pageReqVO.getProductCodeKeyword());
        List<Long> quickFilterProductIds = resolveQuickFilterProductIds(pageReqVO.getQuickFilter());
        List<Long> productIds = intersectProductIds(productNameIds, productCodeIds);
        return intersectProductIds(productIds, quickFilterProductIds);
    }

    private List<Long> intersectProductIds(List<Long> left, List<Long> right) {
        if (left.isEmpty()) {
            return right;
        }
        if (right.isEmpty()) {
            return left;
        }
        left.retainAll(right);
        return left.isEmpty() ? List.of(-1L) : left;
    }

    private List<Long> resolveQuickFilterProductIds(QuickFilter quickFilter) {
        if (quickFilter == null || quickFilter.getValue() == null || quickFilter.getValue().trim().isEmpty()) {
            return Collections.emptyList();
        }
        String value = quickFilter.getValue().trim();
        return switch (StrUtil.blankToDefault(quickFilter.getFieldKey(), "")) {
            case "productName" -> toProductIds(itemMapper.selectListByNameLike(value));
            case "productCode" -> toProductIds(itemMapper.selectListByCodeLike(value));
            default -> Collections.emptyList();
        };
    }

    private boolean isProductQuickFilter(QuickFilter quickFilter) {
        if (quickFilter == null) {
            return false;
        }
        return switch (StrUtil.blankToDefault(quickFilter.getFieldKey(), "")) {
            case "productName", "productCode" -> true;
            default -> false;
        };
    }

    private List<Long> resolveNameKeywordProductIds(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return Collections.emptyList();
        }
        return toProductIds(itemMapper.selectListByNameLike(keyword.trim()));
    }

    private List<Long> resolveCodeKeywordProductIds(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return Collections.emptyList();
        }
        return toProductIds(itemMapper.selectListByCodeLike(keyword.trim()));
    }

    private List<Long> toProductIds(List<MesMdItemDO> matchedProducts) {
        if (CollUtil.isEmpty(matchedProducts)) {
            return List.of(-1L);
        }
        return matchedProducts.stream()
                .map(MesMdItemDO::getId)
                .toList();
    }

    private void addSelectedProductId(List<Long> selectedProductIds, Long productId) {
        if (productId != null) {
            selectedProductIds.add(productId);
        }
    }

    @Override
    public List<MesProWorkOrderDO> getWorkOrderList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return workOrderMapper.selectByIds(ids);
    }

    @Override
    public MesProWorkOrderDO validateWorkOrderConfirmed(Long id) {
        MesProWorkOrderDO workOrder = validateWorkOrderExists(id);
        if (ObjUtil.notEqual(workOrder.getStatus(), MesProWorkOrderStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PRO_WORK_ORDER_NOT_CONFIRMED);
        }
        return workOrder;
    }

    @Override
    public MesProWorkOrderDO validateWorkOrderConfirmedForUpdate(Long id) {
        MesProWorkOrderDO workOrder = validateWorkOrderExistsForUpdate(id);
        if (ObjUtil.notEqual(workOrder.getStatus(), MesProWorkOrderStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PRO_WORK_ORDER_NOT_CONFIRMED);
        }
        return workOrder;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmWorkOrder(Long id) {
        // 1.1 校验存在
        MesProWorkOrderDO workOrder = validateWorkOrderExistsForUpdate(id);
        // 1.2 只有草稿状态才能确认
        if (ObjUtil.notEqual(workOrder.getStatus(), MesProWorkOrderStatusEnum.PREPARE.getStatus())) {
            throw exception(PRO_WORK_ORDER_NOT_PREPARE);
        }

        // 2. 更新状态为已确认
        workOrderMapper.updateById(new MesProWorkOrderDO().setId(id)
                .setStatus(MesProWorkOrderStatusEnum.CONFIRMED.getStatus()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishWorkOrder(Long id) {
        // 1. 校验存在 + 只有已确认状态才能完成
        MesProWorkOrderDO workOrder = validateWorkOrderExistsForUpdate(id);
        if (ObjUtil.notEqual(workOrder.getStatus(), MesProWorkOrderStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PRO_WORK_ORDER_NOT_CONFIRMED);
        }

        // 2. 级联完成所有关联任务
        taskService.finishTaskByOrderId(id);

        // 3. 更新工单状态为已完成
        workOrderMapper.updateById(new MesProWorkOrderDO().setId(id)
                .setStatus(MesProWorkOrderStatusEnum.FINISHED.getStatus())
                .setFinishDate(LocalDateTime.now()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishWorkOrderForRelease(MesReleaseUpstreamClosureCommand command) {
        Long id = command.getWorkOrderId();
        Long decisionId = command.getReleaseDecisionId();
        Long actorId = command.getActorUserId();
        if (id == null || decisionId == null || actorId == null) {
            throw exception(PRO_WORK_ORDER_NOT_EXISTS, id);
        }
        MesProWorkOrderDO order = workOrderMapper.selectByIdForUpdate(id);
        if (order == null) throw exception(PRO_WORK_ORDER_NOT_EXISTS, id);
        boolean finished = MesProWorkOrderStatusEnum.FINISHED.getStatus().equals(order.getStatus());
        if (order.getReleaseDecisionId() != null) {
            // 同一决定重复提交时保留原签署人和放行时间。
            if (finished && decisionId.equals(order.getReleaseDecisionId())) return;
            throw exception(PRO_WORK_ORDER_NOT_CONFIRMED);
        }
        if (!finished && !MesProWorkOrderStatusEnum.CONFIRMED.getStatus().equals(order.getStatus())) {
            throw exception(PRO_WORK_ORDER_NOT_CONFIRMED);
        }
        LocalDateTime now = LocalDateTime.now();
        var update = new MesProWorkOrderDO().setId(id).setReleaseDecisionId(decisionId).setReleasedBy(actorId)
                .setReleasedAt(order.getReleasedAt() == null ? now : order.getReleasedAt());
        if (!finished) {
            taskService.finishTaskByOrderId(id);
            update.setStatus(MesProWorkOrderStatusEnum.FINISHED.getStatus()).setFinishDate(now);
        }
        if (workOrderMapper.updateById(update) != 1) {
            throw new IllegalStateException("上市放行更新工单失败，工单ID=" + id + "，决定ID=" + decisionId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelWorkOrder(Long id) {
        cancelWorkOrderInternal(id, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelWorkOrderFromErp(Long id) {
        cancelWorkOrderInternal(id, true);
    }

    private void cancelWorkOrderInternal(Long id, boolean erpVoided) {
        // Same first lock as frontline submission and the nested handoff audit.
        gxpAuditService.acquireLedgerLock();
        // 1. 校验存在 + 只有已确认状态才能取消
        var cycles = erpVoided ? activeOrderMapper.selectAllCyclesByWorkOrderIdForUpdate(id)
                : activeOrderMapper.selectListByWorkOrderIdForUpdate(id);
        MesProWorkOrderDO workOrder = workOrderMapper.selectByIdForUpdate(id);
        if (workOrder == null) throw exception(PRO_WORK_ORDER_NOT_EXISTS);
        if (erpVoided && Objects.equals(workOrder.getStatus(), MesProWorkOrderStatusEnum.CANCELED.getStatus())) return;
        if (ObjUtil.notEqual(workOrder.getStatus(), MesProWorkOrderStatusEnum.CONFIRMED.getStatus())
                && !(erpVoided && (Objects.equals(workOrder.getStatus(), MesProWorkOrderStatusEnum.FINISHED.getStatus())
                || Objects.equals(workOrder.getStatus(), MesProWorkOrderStatusEnum.PREPARE.getStatus())))) {
            throw exception(PRO_WORK_ORDER_NOT_CONFIRMED);
        }
        if (erpVoided && (workOrder.getReleasedAt() != null || workOrder.getReleaseDecisionId() != null
                || cycles.stream().anyMatch(cycle -> "COMPLETED".equals(cycle.getBusinessStatus())
                || "RELEASED".equals(cycle.getBusinessStatus())
                || cycle.getReleaseDecisionId() != null || cycle.getReleasedAt() != null))) {
            throw exception(PRO_WORK_ORDER_NOT_CONFIRMED);
        }
        for (var cycle : cycles) {
            if ("ACTIVE".equals(cycle.getActiveStatus()) && (!"ACTIVE".equals(cycle.getBusinessStatus())
                    || releaseStateService.isReleaseApplicationLockedForUpdate(cycle.getId()))) {
                throw exception(PRO_WORK_ORDER_NOT_CONFIRMED);
            }
        }

        reportAllocationOrderChangeService.invalidateWorkOrder(id, SecurityFrameworkUtils.getLoginUserId(),
                "工单取消");
        // 2. 级联取消所有关联任务
        taskService.cancelTaskByOrderId(id);
        for (var cycle : cycles) {
            if (!"ACTIVE".equals(cycle.getActiveStatus())) continue;
            if (activeOrderMapper.cancelActiveCycle(cycle.getId(), cycle.getVersion(), LocalDateTime.now()) != 1) {
                throw new IllegalStateException("工单取消时活动周期已变化");
            }
            handoffService.retireCycle(cycle.getId(), SecurityFrameworkUtils.getLoginUserId(), id);
        }

        // 3. 更新工单状态为已取消
        if (workOrderMapper.updateById(new MesProWorkOrderDO().setId(id)
                .setStatus(MesProWorkOrderStatusEnum.CANCELED.getStatus())
                .setCancelDate(LocalDateTime.now())) != 1) throw new IllegalStateException("工单取消写入失败");
    }

    // ==================== 校验方法 ====================

    private void validateWorkOrderSaveData(Long id, MesProWorkOrderSaveReqVO reqVO) {
        if (reqVO.getParentId() != null && !Objects.equals(reqVO.getParentId(), MesProWorkOrderDO.PARENT_ID_NULL)) {
            validateWorkOrderExistsForUpdate(reqVO.getParentId());
        }
        // 1. 校验编码唯一
        validateWorkOrderCodeUnique(id, reqVO.getCode());
        // 2. 校验产品存在
        itemService.validateItemExists(reqVO.getProductId());
        // 3. 校验批次配置（如果产品有 clientFlag=true，则 clientId 必填）
        MesMdItemBatchConfigDO batchConfig = itemBatchConfigService.getItemBatchConfigByItemId(reqVO.getProductId());
        if (batchConfig != null && Boolean.TRUE.equals(batchConfig.getClientFlag()) && reqVO.getClientId() == null) {
            throw exception(MD_CLIENT_NOT_EXISTS);
        }
    }

    private void validateWorkOrderCodeUnique(Long id, String code) {
        if (code == null) {
            return;
        }
        MesProWorkOrderDO workOrder = workOrderMapper.selectByCode(code);
        if (workOrder == null) {
            return;
        }
        if (ObjUtil.notEqual(workOrder.getId(), id)) {
            throw exception(PRO_WORK_ORDER_CODE_DUPLICATE);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProducedQuantity(Long id, BigDecimal incrQuantityProduced) {
        MesProWorkOrderDO order = validateWorkOrderExistsForUpdate(id);
        if (order.getReleaseDecisionId() != null && order.getOutputAccountingStatus() != null) {
            // 旧版已核算或待核实的放行单保留原数量，避免迟到的报工重复累加。
            if (incrQuantityProduced.signum() != 0) {
                log.warn("历史放行工单不重复累加产量，工单ID={}，放行决定ID={}", id, order.getReleaseDecisionId());
            }
            return;
        }
        workOrderMapper.updateProducedQuantity(id, incrQuantityProduced);
    }

    @Override
    public void updateBatchCodeIfBlank(Long id, String batchCode) {
        String trimmedBatchCode = StrUtil.trimToNull(batchCode);
        if (trimmedBatchCode == null) {
            throw exception(WM_PRODUCT_PRODUCE_BATCH_REQUIRED);
        }
        validateWorkOrderExists(id);
        workOrderMapper.updateBatchCodeIfBlank(id, trimmedBatchCode);
    }

    @Override
    public Long getWorkOrderCountByVendorId(Long vendorId) {
        return workOrderMapper.selectCountByVendorId(vendorId);
    }

    @Override
    public MesProWorkOrderTemporaryFreezeStatusRespVO getTemporaryFreezeStatus() {
        MesProScheduleCalendarRuleDO rule = getOrCreateScheduleCalendarRule();
        List<MesProWorkOrderDO> workOrders = workOrderMapper.selectList();
        return buildTemporaryFreezeStatus(rule.getTemporaryFreezeEnabled(), workOrders, 0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProWorkOrderTemporaryFreezeStatusRespVO updateTemporaryFreeze(Boolean enabled) {
        MesProScheduleCalendarRuleDO rule = getOrCreateScheduleCalendarRule();
        int clearedTaskCount = 0;
        if (Boolean.TRUE.equals(enabled)) {
            clearedTaskCount = enableTemporaryFreeze();
        } else {
            workOrderMapper.updateTemporaryFrozenAll(Boolean.FALSE);
        }
        rule.setTemporaryFreezeEnabled(enabled);
        scheduleCalendarRuleMapper.updateById(rule);
        List<MesProWorkOrderDO> refreshedWorkOrders = workOrderMapper.selectList();
        return buildTemporaryFreezeStatus(enabled, refreshedWorkOrders, clearedTaskCount);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateWorkOrderTemporaryFrozen(Long id, Boolean temporaryFrozen) {
        MesProWorkOrderDO workOrder = validateWorkOrderExists(id);
        if (ObjUtil.equal(workOrder.getTemporaryFrozen(), temporaryFrozen)) {
            return;
        }
        if (Boolean.TRUE.equals(temporaryFrozen)) {
            reportAllocationOrderChangeService.invalidateWorkOrder(id, SecurityFrameworkUtils.getLoginUserId(),
                    "工单冻结暂停");
        }
        workOrderMapper.updateTemporaryFrozenByIds(List.of(id), temporaryFrozen);
        if (Boolean.TRUE.equals(temporaryFrozen)) {
            clearOpenScheduleForWorkOrders(List.of(id));
        }
    }

    private int enableTemporaryFreeze() {
        List<MesProWorkOrderDO> workOrders = workOrderMapper.selectList();
        Set<Long> whitelistProductIds = getEnabledRouteProductIds();
        List<Long> freezeIds = new ArrayList<>();
        List<Long> unfreezeIds = new ArrayList<>();
        for (MesProWorkOrderDO workOrder : workOrders) {
            boolean shouldFreeze = !whitelistProductIds.contains(workOrder.getProductId());
            if (shouldFreeze) {
                freezeIds.add(workOrder.getId());
            } else if (Boolean.TRUE.equals(workOrder.getTemporaryFrozen())) {
                unfreezeIds.add(workOrder.getId());
            }
        }
        if (CollUtil.isNotEmpty(unfreezeIds)) {
            workOrderMapper.updateTemporaryFrozenByIds(unfreezeIds, Boolean.FALSE);
        }
        if (CollUtil.isNotEmpty(freezeIds)) {
            Long actorUserId = SecurityFrameworkUtils.getLoginUserId();
            for (Long workOrderId : freezeIds) {
                reportAllocationOrderChangeService.invalidateWorkOrder(workOrderId, actorUserId, "工单冻结暂停");
            }
            workOrderMapper.updateTemporaryFrozenByIds(freezeIds, Boolean.TRUE);
            return clearOpenScheduleForWorkOrders(freezeIds);
        }
        return 0;
    }

    private Set<Long> getEnabledRouteProductIds() {
        List<MesProRouteDO> enabledRoutes = routeMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
        if (CollUtil.isEmpty(enabledRoutes)) {
            return Collections.emptySet();
        }
        List<MesProRouteProductDO> routeProducts = routeProductMapper.selectListByRouteIds(
                enabledRoutes.stream().map(MesProRouteDO::getId).toList());
        return routeProducts.stream()
                .map(MesProRouteProductDO::getItemId)
                .filter(ObjUtil::isNotNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private int clearOpenScheduleForWorkOrders(Collection<Long> workOrderIds) {
        List<MesProTaskDO> tasks = taskMapper.selectListByWorkOrderIds(workOrderIds);
        List<Long> openTaskIds = tasks.stream()
                .filter(task -> !MesProTaskStatusEnum.isEndStatus(task.getStatus()))
                .map(MesProTaskDO::getId)
                .toList();
        if (CollUtil.isNotEmpty(openTaskIds)) {
            taskDependencyMapper.deleteByTaskIds(openTaskIds);
            taskScheduleExtMapper.deleteByTaskIds(openTaskIds);
            scheduleIssueMapper.deleteByTaskIds(openTaskIds);
            for (Long taskId : openTaskIds) {
                taskMapper.deleteById(taskId);
            }
        }
        scheduleIssueMapper.deleteByWorkOrderIds(workOrderIds);
        for (Long workOrderId : workOrderIds) {
            workOrderMapper.updateQuantityScheduled(workOrderId, BigDecimal.ZERO);
        }
        return openTaskIds.size();
    }

    private MesProWorkOrderTemporaryFreezeStatusRespVO buildTemporaryFreezeStatus(Boolean enabled,
                                                                                  List<MesProWorkOrderDO> workOrders,
                                                                                  int clearedTaskCount) {
        int frozenCount = (int) workOrders.stream().filter(workOrder -> Boolean.TRUE.equals(workOrder.getTemporaryFrozen())).count();
        MesProWorkOrderTemporaryFreezeStatusRespVO response = new MesProWorkOrderTemporaryFreezeStatusRespVO();
        response.setEnabled(Boolean.TRUE.equals(enabled));
        response.setTotalWorkOrderCount(workOrders.size());
        response.setFrozenWorkOrderCount(frozenCount);
        response.setUnfrozenWorkOrderCount(workOrders.size() - frozenCount);
        response.setClearedTaskCount(clearedTaskCount);
        return response;
    }

    private MesProScheduleCalendarRuleDO getOrCreateScheduleCalendarRule() {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        MesProScheduleCalendarRuleDO rule = scheduleCalendarRuleMapper.selectByTenantId(tenantId);
        if (rule != null) {
            return rule;
        }
        MesProScheduleCalendarRuleDO create = MesProScheduleCalendarRuleDO.builder()
                .skipStatutoryHolidays(Boolean.FALSE)
                .weekendRestMode("SINGLE")
                .dateShiftModeByDateJson("{}")
                .temporaryFreezeEnabled(Boolean.FALSE)
                .remark("INIT")
                .build();
        create.setTenantId(tenantId);
        scheduleCalendarRuleMapper.insert(create);
        return create;
    }

}
