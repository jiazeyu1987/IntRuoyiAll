package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.signature.service.SignatureBusinessTime;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationBatchOptionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationOrderOptionRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationBatchOptionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrDeviationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrDeviationCreateRequestDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationCreateRequestMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpWriteOperation;
import com.alibaba.fastjson.JSON;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import cn.hutool.core.util.StrUtil;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_ORDER_SOURCE_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_BATCH_MARKET_RELEASED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_BATCH_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_IDEMPOTENCY_KEY_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_INITIATOR_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_MARKET_RELEASE_BLOCKED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_LEVEL_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_CATEGORY_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_REQUIRED_CONTENT_MISSING;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_CREATE_FAILED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_SIGNATURE_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_FORMAL_ACTIVE_SOURCE_REQUIRED;

@Service
public class MesProEdhrDeviationServiceImpl implements MesProEdhrDeviationService {
    @jakarta.annotation.Resource private MesProEdhrDeviationAccessService accessService;

    public static final String STATUS_OPEN = "OPEN";
    public static final String STATUS_CLOSED = "CLOSED";
    public static final String LEVEL_NORMAL = "NORMAL";
    public static final String LEVEL_CRITICAL = "CRITICAL";
    private static final Set<String> CATEGORY_CODES = Set.of(
            "PRODUCTION_PROCESS", "PRODUCTION_UTILITY", "INSPECTION", "VALIDATION_CONFIRMATION",
            "MATERIAL_MANAGEMENT", "DOCUMENT_RECORD", "PRODUCT_RELEASE", "OTHER_SYSTEM");

    private final MesProEdhrDeviationMapper deviationMapper;
    private final MesProEdhrDeviationCreateRequestMapper createRequestMapper;
    private final MesProEdhrBatchExecutionMapper batchExecutionMapper;
    private final MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    private final MesProEdhrDeviationNumberGenerator numberGenerator;
    private final MesProBatchRecordExecutionSignatureService executionSignatureService;
    private final GxpAuditService gxpAuditService;
    @Resource
    private MesProEdhrNonconformanceReviewMapper nonconformanceReviewMapper;
    @Resource
    private MesProEdhrBatchExecutionOriginMapper batchExecutionOriginMapper;
    @Resource
    private MesProEdhrWorkTaskService workTaskService;
    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper workOrderMapper;

    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper activeOrderMapper;

    @Resource private MesDeviationAdministratorService administratorService;

    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationOrderMapper deviationOrderMapper;

    @Override
    public PageResult<MesProEdhrDeviationOrderOptionRespVO> getOrderOptions(MesProEdhrDeviationBatchOptionPageReqVO reqVO) {
        var page = deviationOrderMapper.selectOptionsPage(reqVO, TenantContextHolder.getRequiredTenantId());
        return new PageResult<>(page.getList().stream().map(order -> new MesProEdhrDeviationOrderOptionRespVO()
                .setWorkOrderId(order.getId()).setWorkOrderCode(order.getCode()).setBatchCode(order.getBatchCode())).toList(), page.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @GxpWriteOperation(operationId = "edhr.deviation.create")
    @MesWorkflowOperation("DEVIATION_CREATE_BY_ORDER")
    public MesProEdhrDeviationRespVO createByWorkOrder(Long actorUserId, MesProEdhrDeviationCreateReqVO reqVO) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("actorUserId", actorUserId);
        MesWorkflowDiagnostics.reference("workOrderId", reqVO == null ? null : reqVO.getWorkOrderId());
        MesWorkflowDiagnostics.reference("activeOrderId", reqVO == null ? null : reqVO.getActiveOrderId());
        MesWorkflowDiagnostics.reference("batchExecutionId", reqVO == null ? null : reqVO.getBatchExecutionId());

        if (reqVO.getWorkOrderId() == null || reqVO.getWorkOrderId() <= 0
                || reqVO.getActiveOrderId() != null || reqVO.getBatchExecutionId() != null) {
            throw exception(PRO_EDHR_DEVIATION_ORDER_SOURCE_INVALID, "请选择生产订单号，执行批次和批记录由系统关联");
        }
        return createInternal(actorUserId, reqVO, true);
    }

    private MesProcessPoolActiveOrderDO resolveProductionOrderSource(MesProEdhrDeviationCreateReqVO reqVO) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var sources = activeOrderMapper.selectDeviationSourcesForUpdate(tenantId, reqVO.getWorkOrderId());
        if (sources.size() != 1) {
            throw exception(PRO_EDHR_DEVIATION_ORDER_SOURCE_INVALID, sources.isEmpty() ? "生产订单没有有效执行批次，不能发起偏差" : "生产订单存在多个执行批次，无法唯一关联偏差来源");
        }
        var order = sources.get(0);
        if (!Objects.equals(order.getTenantId(), tenantId) || !Objects.equals(order.getWorkOrderId(), reqVO.getWorkOrderId())
                || !Set.of("ACTIVE", "CLOSED").contains(order.getActiveStatus())
                || !Set.of("ACTIVE", "COMPLETED", "RELEASED").contains(order.getBusinessStatus())) {
            throw exception(PRO_EDHR_DEVIATION_ORDER_SOURCE_INVALID, "生产订单执行批次已失效");
        }
        var workOrder = workOrderMapper.selectById(reqVO.getWorkOrderId());
        if (workOrder == null || !Objects.equals(workOrder.getTenantId(), tenantId)) {
            throw exception(PRO_EDHR_DEVIATION_ORDER_SOURCE_INVALID, "生产订单不存在或不属于当前租户");
        }
        var batches = getBatchOptionsByActiveOrder(order.getId()).stream()
                .filter(batch -> !Objects.equals(batch.getBatchStatus(), MesProEdhrBatchExecutionMapper.BATCH_STATUS_VOIDED)).toList();
        if (batches.size() > 1) throw exception(PRO_EDHR_DEVIATION_ORDER_SOURCE_INVALID, "生产订单对应多个正式批记录，无法唯一关联偏差来源");
        if (batches.isEmpty() && !"ACTIVE".equals(order.getBusinessStatus())) {
            throw exception(PRO_EDHR_DEVIATION_ORDER_SOURCE_INVALID, "已完工订单缺少正式批记录");
        }
        reqVO.setActiveOrderId(order.getId());
        reqVO.setBatchExecutionId(batches.isEmpty() ? null : batches.get(0).getBatchExecutionId());
        return order;
    }

    @Override
    public List<MesProEdhrDeviationBatchOptionRespVO> getCreationBatchOptionsByActiveOrder(Long actorUserId, Long activeOrderId) {
        requireOrderLeader(actorUserId, activeOrderId);
        return getBatchOptionsByActiveOrder(activeOrderId);
    }

    private void requireOrderLeader(Long actorUserId, Long activeOrderId) {
        var order = activeOrderId == null ? null : activeOrderMapper.selectById(activeOrderId);
        validateOrderLeader(actorUserId, order);
    }

    private void validateOrderLeader(Long actorUserId,
            cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO order) {
        if (actorUserId == null || order == null
                || !Objects.equals(order.getTenantId(), TenantContextHolder.getRequiredTenantId())
                || !Objects.equals(order.getLeaderUserId(), actorUserId)
                || !"ACTIVE".equals(order.getActiveStatus()) || !"ACTIVE".equals(order.getBusinessStatus())) {
            throw exception(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_HANDLING_PERMISSION_DENIED,
                    "仅当前有效订单的生产组长可发起偏差");
        }
    }

    @Override
    public List<MesProEdhrDeviationBatchOptionRespVO> getBatchOptionsByActiveOrder(Long activeOrderId) {
        if (activeOrderId == null || activeOrderId <= 0) {
            throw readableBusinessFailure(PRO_EDHR_DEVIATION_BATCH_NOT_EXISTS, new Object[]{}, activeOrderId);
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return batchExecutionOriginMapper.selectListByTraceFilter(activeOrderId, null, null, null).stream()
                .filter(origin -> MesProEdhrBatchTraceFormalSourceResolver.isActiveOrderEntryType(origin.getEntryType()))
                .map(origin -> {
                    var batch = batchExecutionMapper.selectByTenantIdAndId(tenantId, origin.getBatchExecutionId());
                    if (batch == null) throw exception(PRO_EDHR_BATCH_FORMAL_ACTIVE_SOURCE_REQUIRED);
                    return batch;
                })
                .filter(batch -> !Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionMapper.BATCH_STATUS_VOIDED))
                .collect(java.util.stream.Collectors.toMap(MesProEdhrBatchExecutionDO::getId, batch -> batch,
                        (left, right) -> left, java.util.LinkedHashMap::new))
                .values().stream()
                .map(batch -> new MesProEdhrDeviationBatchOptionRespVO()
                        .setBatchExecutionId(batch.getId()).setBatchExecutionCode(batch.getBatchExecutionCode())
                        .setWorkOrderId(batch.getWorkOrderId()).setWorkOrderCode(batch.getWorkOrderCode())
                        .setBatchCode(batch.getBatchCode()).setProductCode(batch.getProductCode())
                        .setProductName(batch.getProductName()).setRouteName(batch.getRouteName())
                        .setBatchStatus(batch.getStatus()))
                .toList();
    }

    public MesProEdhrDeviationServiceImpl(MesProEdhrDeviationMapper deviationMapper,
                                         MesProEdhrDeviationCreateRequestMapper createRequestMapper,
                                         MesProEdhrBatchExecutionMapper batchExecutionMapper,
                                         MesProEdhrReleaseTransactionMapper releaseTransactionMapper,
                                         MesProEdhrDeviationNumberGenerator numberGenerator,
                                         MesProBatchRecordExecutionSignatureService executionSignatureService,
                                         GxpAuditService gxpAuditService) {
        this.deviationMapper = deviationMapper;
        this.createRequestMapper = createRequestMapper;
        this.batchExecutionMapper = batchExecutionMapper;
        this.releaseTransactionMapper = releaseTransactionMapper;
        this.numberGenerator = numberGenerator;
        this.executionSignatureService = executionSignatureService;
        this.gxpAuditService = gxpAuditService;
    }

    @Override
    public PageResult<MesProEdhrDeviationBatchOptionRespVO> getBatchOptions(
            MesProEdhrDeviationBatchOptionPageReqVO reqVO) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        PageResult<MesProEdhrBatchExecutionDO> page =
                batchExecutionMapper.selectDeviationOptionsPage(reqVO, tenantId, reqVO.getSearch());
        List<MesProEdhrDeviationBatchOptionRespVO> rows = page.getList().stream()
                .map(batch -> new MesProEdhrDeviationBatchOptionRespVO()
                        .setBatchExecutionId(batch.getId())
                        .setBatchExecutionCode(batch.getBatchExecutionCode())
                        .setWorkOrderId(batch.getWorkOrderId())
                        .setWorkOrderCode(batch.getWorkOrderCode())
                        .setBatchCode(batch.getBatchCode())
                        .setProductCode(batch.getProductCode())
                        .setProductName(batch.getProductName())
                        .setRouteName(batch.getRouteName())
                        .setBatchStatus(batch.getStatus()))
                .toList();
        return new PageResult<>(rows, page.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @GxpWriteOperation(operationId = "edhr.deviation.create")
    @MesWorkflowOperation("DEVIATION_CREATE")
    public MesProEdhrDeviationRespVO create(Long actorUserId, MesProEdhrDeviationCreateReqVO reqVO) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("actorUserId", actorUserId);
        MesWorkflowDiagnostics.reference("workOrderId", reqVO == null ? null : reqVO.getWorkOrderId());
        MesWorkflowDiagnostics.reference("activeOrderId", reqVO == null ? null : reqVO.getActiveOrderId());
        MesWorkflowDiagnostics.reference("batchExecutionId", reqVO == null ? null : reqVO.getBatchExecutionId());

        return createInternal(actorUserId, reqVO, false);
    }

    private MesProEdhrDeviationRespVO createInternal(Long actorUserId, MesProEdhrDeviationCreateReqVO reqVO, boolean byWorkOrder) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (actorUserId == null || actorUserId <= 0) {
            throw exception(PRO_EDHR_DEVIATION_INITIATOR_REQUIRED);
        }
        String idempotencyKey = reqVO.getIdempotencyKey();
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw exception(PRO_EDHR_DEVIATION_IDEMPOTENCY_KEY_REQUIRED);
        }
        MesWorkflowDiagnostics.stage("VALIDATE_DEVIATION_SOURCE");
        validateCreateRequest(reqVO);
        if (!byWorkOrder && reqVO.getActiveOrderId() != null) {
            requireOrderLeader(actorUserId, reqVO.getActiveOrderId());
            if (reqVO.getReceiverId() == null || reqVO.getReceiverId() <= 0) {
                throw exception(PRO_EDHR_DEVIATION_REQUIRED_CONTENT_MISSING);
            }
        } else {
            // Standalone deviations belong to the initiating administrator, never a client-selected user.
            reqVO.setReceiverId(actorUserId);
            reqVO.setReceiverName(null);
        }
        String payloadHash = buildCreatePayloadHash(reqVO);
        // A completed request can be replayed without a credential. A new request must authenticate.
        var signer = StrUtil.isBlank(reqVO.getSignaturePassword()) ? null
                : executionSignatureService.authenticateDeviation(actorUserId, reqVO.getSignaturePassword(), idempotencyKey);

        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesDeviationAdministratorRespVO receiver;
        try {
            receiver = administratorService.requireReceiver(reqVO.getReceiverId());
        } catch (cn.iocoder.yudao.framework.common.exception.ServiceException ex) {
            if (byWorkOrder && ex.getCode().equals(MesProEdhrWorkTaskErrorCodeConstants.PRO_EDHR_DEVIATION_ADMINISTRATOR_REQUIRED.getCode())) {
                throw new cn.iocoder.yudao.framework.common.exception.ServiceException(ex.getCode(),
                        "独立发起偏差由当前账号接收。当前账号不具备有效偏差管理员资格，请联系租户管理员核查账号、角色、查询与处理及工作任务查询权限和租户套餐授权，或使用具备资格的账号登录");
            }
            throw ex;
        }
        if (createRequestMapper.reserveOrLock(tenantId, idempotencyKey, payloadHash) < 0) {
            throw new IllegalStateException("EDHR_DEVIATION_IDEMPOTENCY_RESERVATION_FAILED");
        }
        MesProEdhrDeviationCreateRequestDO request = createRequestMapper.selectForUpdate(tenantId, idempotencyKey);
        if (request == null || !Objects.equals(request.getPayloadHash(), payloadHash)) {
            throw readableBusinessFailure(PRO_EDHR_DEVIATION_IDEMPOTENCY_CONFLICT, new Object[]{}, idempotencyKey);
        }
        if (request.getDeviationId() != null) {
            MesProEdhrDeviationDO existing = deviationMapper.selectByTenantAndId(tenantId, request.getDeviationId());
            if (existing == null) {
                throw new IllegalStateException("EDHR_DEVIATION_IDEMPOTENCY_RESULT_MISSING");
            }
            if (!Objects.equals(existing.getInitiatorUserId(), actorUserId)
                    || !Objects.equals(existing.getCreateIdempotencyKey(), idempotencyKey)
                    || !Objects.equals(existing.getCreatePayloadHash(), payloadHash)) {
                throw readableBusinessFailure(PRO_EDHR_DEVIATION_IDEMPOTENCY_CONFLICT, new Object[]{}, idempotencyKey);
            }
            executionSignatureService.requireDeviationInitiationReceipt(actorUserId, existing.getId(),
                    existing.getInitiatorSignatureId(), existing.getInitiatorContentHash());
            return toResp(existing);
        }
        if (signer == null) {
            throw exception(PRO_EDHR_DEVIATION_SIGNATURE_REQUIRED);
        }

        // The active-order lock serializes creation with completion/rework; a batch is never fabricated.
        var order = byWorkOrder ? resolveProductionOrderSource(reqVO)
                : reqVO.getActiveOrderId() == null ? null : activeOrderMapper.selectByIdForUpdate(reqVO.getActiveOrderId());
        if (!byWorkOrder && reqVO.getActiveOrderId() != null) validateOrderLeader(actorUserId, order);
        if (order == null && reqVO.getBatchExecutionId() == null) throw exception(PRO_EDHR_BATCH_FORMAL_ACTIVE_SOURCE_REQUIRED);
        MesProEdhrBatchExecutionDO batch = null;
        if (reqVO.getBatchExecutionId() != null) {
            batch = batchExecutionMapper.selectByTenantIdAndIdForUpdate(tenantId, reqVO.getBatchExecutionId());
            if (batch == null || !Objects.equals(tenantId, batch.getTenantId())
                    || !Objects.equals(reqVO.getBatchExecutionId(), batch.getId())
                    || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionMapper.BATCH_STATUS_VOIDED))
                throw readableBusinessFailure(PRO_EDHR_DEVIATION_BATCH_NOT_EXISTS, new Object[]{}, reqVO.getBatchExecutionId());
            var origins = batchExecutionOriginMapper.selectListByBatchExecutionId(batch.getId());
            boolean formallyLinked = origins.stream().anyMatch(origin -> origin.getActiveOrderId() != null
                    && MesProEdhrBatchTraceFormalSourceResolver.isActiveOrderEntryType(origin.getEntryType()));
            if (!formallyLinked) throw exception(PRO_EDHR_BATCH_FORMAL_ACTIVE_SOURCE_REQUIRED);
            if (order != null && (!Objects.equals(order.getWorkOrderId(), batch.getWorkOrderId())
                    || origins.stream().noneMatch(origin -> Objects.equals(origin.getActiveOrderId(), reqVO.getActiveOrderId())
                    && MesProEdhrBatchTraceFormalSourceResolver.isActiveOrderEntryType(origin.getEntryType()))))
                throw exception(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_ACTIVE_ORDER_SOURCE_INVALID);
            if (releaseTransactionMapper.selectListByTenantAndBatchExecutionIdForUpdate(tenantId, batch.getId()).stream()
                    .anyMatch(tx -> "RELEASED".equals(tx.getReleaseStatus())))
                throw readableBusinessFailure(PRO_EDHR_DEVIATION_BATCH_MARKET_RELEASED, new Object[]{}, batch.getId());
        } else if (!byWorkOrder && !getBatchOptionsByActiveOrder(order.getId()).isEmpty()) {
            throw exception(PRO_EDHR_BATCH_FORMAL_ACTIVE_SOURCE_REQUIRED);
        }
        var workOrder = batch != null || order == null ? null : workOrderMapper.selectById(order.getWorkOrderId());
        if (batch == null && order != null && workOrder == null) throw exception(PRO_EDHR_BATCH_FORMAL_ACTIVE_SOURCE_REQUIRED);

        String deviationCode = numberGenerator.nextCode(tenantId);
        LocalDateTime initiatedAt = LocalDateTime.now(MesProEdhrDeviationNumberGenerator.BUSINESS_ZONE);
        String initiatorName = trimToNull(SecurityFrameworkUtils.getLoginUserNickname());
        MesProEdhrDeviationDO deviation = new MesProEdhrDeviationDO()
                .setTenantId(tenantId)
                .setDeviationCode(deviationCode)
                .setActiveOrderId(order == null ? null : order.getId())
                .setBatchExecutionId(batch == null ? null : batch.getId())
                .setBatchExecutionCode(batch == null ? null : batch.getBatchExecutionCode())
                .setWorkOrderId(batch == null ? workOrder.getId() : batch.getWorkOrderId())
                .setWorkOrderCode(batch == null ? workOrder.getCode() : batch.getWorkOrderCode())
                .setBatchCode(batch == null ? workOrder.getBatchCode() : batch.getBatchCode())
                .setLevel(reqVO.getLevel())
                .setDiscoveryDepartmentId(reqVO.getDiscoveryDepartmentId())
                .setDiscoveryDepartmentName(trimToNull(reqVO.getDiscoveryDepartmentName()))
                .setDiscovererId(reqVO.getDiscovererId())
                .setDiscovererName(trimToNull(reqVO.getDiscovererName()))
                .setDiscoveredAt(reqVO.getDiscoveredAt())
                .setDiscoveryLocation(trimToNull(reqVO.getDiscoveryLocation()))
                .setProductName(trimToNull(reqVO.getProductName()))
                .setProductSpecification(trimToNull(reqVO.getProductSpecification()))
                .setEquipmentOrSystem(trimToNull(reqVO.getEquipmentOrSystem()))
                .setReportedAt(reqVO.getReportedAt())
                .setReceiverId(reqVO.getReceiverId())
                .setReceiverName(receiver.getNickname())
                .setCategoryCodesJson(JSON.toJSONString(normalizedCategoryCodes(reqVO)))
                .setDescription(reqVO.getDescription().trim())
                .setEmergencyAction(trimToNull(reqVO.getEmergencyAction()))
                .setLevelBasis(reqVO.getLevelBasis().trim())
                .setInitiatorUserId(actorUserId)
                .setInitiatorName(initiatorName)
                .setInitiatedAt(initiatedAt)
                .setStatus(STATUS_OPEN)
                .setCreateIdempotencyKey(idempotencyKey)
                .setCreatePayloadHash(payloadHash)
                .setVersion(1);
        MesWorkflowDiagnostics.stage("PERSIST_DEVIATION");
        if (deviationMapper.insert(deviation) != 1 || deviation.getId() == null) {
            throw exception(PRO_EDHR_DEVIATION_CREATE_FAILED);
        }
        String canonicalContent = canonicalInitiationContent(deviation);
        String contentHash = DigestUtil.sha256Hex(canonicalContent);
        MesWorkflowDiagnostics.reference("deviationId", deviation.getId());
        MesWorkflowDiagnostics.stage("SIGN_DEVIATION_INITIATION");
        Long signatureId = batch == null ? executionSignatureService.recordActiveOrderDeviationInitiationSignature(
                actorUserId, order.getId(), deviation.getId(), deviationCode, workOrder.getCode(),
                signer, contentHash) : executionSignatureService.recordDeviationInitiationSignature(
                actorUserId,
                batch.getId(),
                deviation.getId(),
                deviationCode,
                batch.getBatchExecutionCode(),
                signer,
                contentHash);
        if (signatureId == null || signatureId <= 0) {
            throw exception(PRO_EDHR_DEVIATION_CREATE_FAILED);
        }
        if (deviationMapper.attachInitiatorSignature(
                tenantId, deviation.getId(), signatureId, contentHash, initiatorName) != 1) {
            throw exception(PRO_EDHR_DEVIATION_CREATE_FAILED);
        }
        deviation.setInitiatorSignatureId(signatureId)
                .setInitiatorContentHash(contentHash)
                .setInitiatorName(initiatorName);
        if (createRequestMapper.linkDeviation(tenantId, idempotencyKey, payloadHash, deviation.getId()) != 1) {
            throw exception(PRO_EDHR_DEVIATION_CREATE_FAILED);
        }
        appendInitiationAudit(tenantId, deviation, canonicalContent, contentHash);
        if (deviation.getReceiverId() != null) {
            workTaskService.assignDeviationTask(deviation, MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_RECEIVE,
                    deviation.getReceiverId(), "偏差接收与初始调查：" + deviation.getDeviationCode());
        }
        return toResp(deviation);
    }

    @Override
    public PageResult<MesProEdhrDeviationRespVO> getPage(MesProEdhrDeviationPageReqVO reqVO) {
        reqVO.setScopedReaderId(accessService.scopedReader());
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Page<MesProEdhrDeviationDO> page = deviationMapper.selectPageByTenant(
                new Page<>(reqVO.getPageNo(), reqVO.getPageSize()), tenantId, reqVO.getStatus(),
                reqVO.getLevel(), reqVO.getBatchExecutionId(), reqVO.getActiveOrderId(), reqVO.getSearch(), reqVO.getSortField(),
                reqVO.getSortOrder(), reqVO.getInitiatedAtStart(), reqVO.getInitiatedAtEnd(), reqVO);
        List<Long> batchIds = page.getRecords().stream()
                .filter(row -> STATUS_OPEN.equals(row.getStatus()) && LEVEL_CRITICAL.equals(row.getLevel()))
                .map(MesProEdhrDeviationDO::getBatchExecutionId).filter(Objects::nonNull).distinct().toList();
        Map<Long, MesProEdhrBatchExecutionDO> batches = batchIds.isEmpty() ? Map.of()
                : batchExecutionMapper.selectList(new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                        .eq(MesProEdhrBatchExecutionDO::getTenantId, tenantId)
                        .in(MesProEdhrBatchExecutionDO::getId, batchIds)).stream()
                        .collect(Collectors.toMap(MesProEdhrBatchExecutionDO::getId, batch -> batch));
        List<Long> reviewableBatchIds = batches.values().stream()
                .filter(batch -> batchTransferBlockedReason(batch) == null)
                .map(MesProEdhrBatchExecutionDO::getId).toList();
        Map<Long, Long> pendingCounts = reviewableBatchIds.isEmpty() ? Map.of()
                : nonconformanceReviewMapper.selectList(new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                        .select(MesProEdhrNonconformanceReviewDO::getBatchExecutionId)
                        .eq(MesProEdhrNonconformanceReviewDO::getTenantId, tenantId)
                        .in(MesProEdhrNonconformanceReviewDO::getBatchExecutionId, reviewableBatchIds)
                        .eq(MesProEdhrNonconformanceReviewDO::getReviewStatus,
                                MesProEdhrNonconformanceReviewMapper.STATUS_PENDING_REVIEW)).stream()
                        .collect(Collectors.groupingBy(MesProEdhrNonconformanceReviewDO::getBatchExecutionId,
                                Collectors.counting()));
        List<Long> reviewIds = page.getRecords().stream().map(MesProEdhrDeviationDO::getNonconformanceReviewId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, MesProEdhrNonconformanceReviewDO> reviews = reviewIds.isEmpty() ? Map.of()
                : nonconformanceReviewMapper.selectList(new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                        .eq(MesProEdhrNonconformanceReviewDO::getTenantId, tenantId)
                        .in(MesProEdhrNonconformanceReviewDO::getId, reviewIds)).stream()
                        .collect(Collectors.toMap(MesProEdhrNonconformanceReviewDO::getId, review -> review));
        return new PageResult<>(page.getRecords().stream().map(row -> applyTransferEligibility(row,
                toResp(row, row.getNonconformanceReviewId() == null ? null : reviews.get(row.getNonconformanceReviewId())),
                row.getBatchExecutionId() == null ? null : batches.get(row.getBatchExecutionId()),
                batchId -> {
                    long count = pendingCounts.getOrDefault(batchId, 0L);
                    if (count > 1) {
                        throw new org.apache.ibatis.exceptions.TooManyResultsException(
                                "Expected one result (or null) to be returned by selectOne(), but found: " + count);
                    }
                    return count == 1;
                })).toList(), page.getTotal());
    }

    @Override
    public MesProEdhrDeviationRespVO get(Long id) {
        if (id == null || id <= 0) {
            throw readableBusinessFailure(PRO_EDHR_DEVIATION_BATCH_NOT_EXISTS, new Object[]{}, id);
        }
        MesProEdhrDeviationDO deviation = deviationMapper.selectByTenantAndId(
                TenantContextHolder.getRequiredTenantId(), id);
        if (deviation == null) {
            throw readableBusinessFailure(PRO_EDHR_DEVIATION_BATCH_NOT_EXISTS, new Object[]{}, id);
        }
        var response = toRespWithTransferEligibility(deviation);
        if (deviation.getInitiatorSignatureId() != null) {
            var signature = executionSignatureService.readDeviationInitiation(deviation.getInitiatorUserId(),
                    deviation.getId(), deviation.getInitiatorSignatureId(), deviation.getInitiatorContentHash());
            response.setInitiatorSignedAt(signature.signedAt()).setInitiatorCompletedAt(signature.completedAt());
        }
        return response;
    }

    private MesProEdhrDeviationRespVO toRespWithTransferEligibility(MesProEdhrDeviationDO deviation) {
        MesProEdhrDeviationRespVO response = toResp(deviation);
        MesProEdhrBatchExecutionDO batch = STATUS_OPEN.equals(deviation.getStatus())
                && LEVEL_CRITICAL.equals(deviation.getLevel()) && deviation.getBatchExecutionId() != null
                ? batchExecutionMapper.selectByTenantIdAndId(
                        TenantContextHolder.getRequiredTenantId(), deviation.getBatchExecutionId()) : null;
        return applyTransferEligibility(deviation, response, batch,
                batchId -> nonconformanceReviewMapper.selectPendingByBatchExecutionId(batchId) != null);
    }

    private MesProEdhrDeviationRespVO applyTransferEligibility(MesProEdhrDeviationDO deviation,
            MesProEdhrDeviationRespVO response, MesProEdhrBatchExecutionDO batch, Predicate<Long> hasPendingReview) {
        response.setCanTransferToNcr(false);
        if (!STATUS_OPEN.equals(deviation.getStatus()) || !LEVEL_CRITICAL.equals(deviation.getLevel())) {
            return response.setTransferToNcrBlockedReason(!STATUS_OPEN.equals(deviation.getStatus()) ? "偏差已关闭" : "普通偏差不转审");
        }
        if (deviation.getBatchExecutionId() == null && deviation.getActiveOrderId() != null) {
            var order = activeOrderMapper.selectById(deviation.getActiveOrderId());
            if (order == null || !Objects.equals(order.getTenantId(), TenantContextHolder.getRequiredTenantId())
                    || !"ACTIVE".equals(order.getActiveStatus()))
                return response.setTransferToNcrBlockedReason("原订单已退役或不可转审，请继续调查并按常规关闭偏差");
            var formalBatches = getBatchOptionsByActiveOrder(order.getId());
            if (formalBatches.size() > 1 || (formalBatches.isEmpty() && !"ACTIVE".equals(order.getBusinessStatus())))
                return response.setTransferToNcrBlockedReason("订单正式批记录关系不完整，不能转审");
            if (!formalBatches.isEmpty()) {
                var formalBatch = batchExecutionMapper.selectByTenantIdAndId(
                        TenantContextHolder.getRequiredTenantId(), formalBatches.get(0).getBatchExecutionId());
                String formalReason = batchTransferBlockedReason(formalBatch);
                if (formalReason != null) return response.setTransferToNcrBlockedReason(formalReason);
            }
            if (nonconformanceReviewMapper.selectFirstBlockingByWorkOrderId(order.getWorkOrderId()) != null)
                return response.setTransferToNcrBlockedReason("关联订单已有待处置不合格审批");
            return response.setCanTransferToNcr(true);
        }
        String reason = batchTransferBlockedReason(batch);
        if (reason != null) {
            return response.setTransferToNcrBlockedReason(reason);
        }
        if (hasPendingReview.test(batch.getId())) {
            return response.setTransferToNcrBlockedReason("关联批次已有待处置不合格审批，暂不能重复转审；可继续常规调查，原评审处理后请刷新转审状态");
        }
        return response.setCanTransferToNcr(true);
    }

    private String batchTransferBlockedReason(MesProEdhrBatchExecutionDO batch) {
        if (batch == null || batch.getStatus() == null) {
            return "关联批次状态缺失，不能转审，请联系管理员核对；偏差调查记录仍可查看";
        }
        return switch (batch.getStatus()) {
            case MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_REJECTED ->
                    "原批次已返工退役，不能再发起不合格审批；请继续调查并按常规关闭偏差";
            case MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_VOIDED ->
                    "关联批次已作废，不能发起不合格审批；请继续调查并按常规关闭偏差";
            case MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_ARCHIVED,
                 MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CLOSED ->
                    "关联批次已关闭或归档，不能发起不合格审批；请继续调查并按常规关闭偏差";
            case MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_FROZEN ->
                    "关联批次已冻结，暂不能重复转审；可继续常规调查，原评审处理后请刷新转审状态";
            default -> null;
        };
    }

    @Override
    public void ensureNoOpenDeviationForMarketRelease(Long tenantId, Long batchExecutionId) {
        if (tenantId == null || !Objects.equals(tenantId, TenantContextHolder.getRequiredTenantId())) {
            throw new IllegalStateException("EDHR_DEVIATION_TENANT_CONTEXT_MISMATCH");
        }
        if (deviationMapper.selectOpenIdByTenantAndBatchExecutionIdForUpdate(tenantId, batchExecutionId) != null) {
            throw readableBusinessFailure(PRO_EDHR_DEVIATION_MARKET_RELEASE_BLOCKED, new Object[]{}, batchExecutionId);
        }
    }

    private void validateCreateRequest(MesProEdhrDeviationCreateReqVO reqVO) {
        if (!LEVEL_NORMAL.equals(reqVO.getLevel()) && !LEVEL_CRITICAL.equals(reqVO.getLevel())) {
            throw exception(PRO_EDHR_DEVIATION_LEVEL_INVALID);
        }
        if (reqVO.getCategoryCodes() == null || reqVO.getCategoryCodes().isEmpty()
                || reqVO.getCategoryCodes().stream().anyMatch(code -> !CATEGORY_CODES.contains(code))) {
            throw exception(PRO_EDHR_DEVIATION_CATEGORY_INVALID);
        }
        if (reqVO.getDescription() == null || reqVO.getDescription().isBlank()
                || reqVO.getLevelBasis() == null || reqVO.getLevelBasis().isBlank()) {
            throw exception(PRO_EDHR_DEVIATION_REQUIRED_CONTENT_MISSING);
        }
    }

    String buildCreatePayloadHash(MesProEdhrDeviationCreateReqVO reqVO) {
        Map<String, Object> payload = new TreeMap<>();
        if (reqVO.getWorkOrderId() != null) payload.put("workOrderId", reqVO.getWorkOrderId());
        if (reqVO.getActiveOrderId() != null) {
            payload.put("activeOrderId", reqVO.getActiveOrderId());
        }
        payload.put("batchExecutionId", reqVO.getBatchExecutionId());
        payload.put("level", reqVO.getLevel());
        payload.put("discoveryDepartmentId", reqVO.getDiscoveryDepartmentId());
        payload.put("discoveryDepartmentName", trimToNull(reqVO.getDiscoveryDepartmentName()));
        payload.put("discovererId", reqVO.getDiscovererId());
        payload.put("discovererName", trimToNull(reqVO.getDiscovererName()));
        payload.put("discoveredAt", reqVO.getDiscoveredAt());
        payload.put("discoveryLocation", trimToNull(reqVO.getDiscoveryLocation()));
        payload.put("productName", trimToNull(reqVO.getProductName()));
        payload.put("productSpecification", trimToNull(reqVO.getProductSpecification()));
        payload.put("equipmentOrSystem", trimToNull(reqVO.getEquipmentOrSystem()));
        payload.put("reportedAt", reqVO.getReportedAt());
        payload.put("receiverId", reqVO.getReceiverId());
        payload.put("receiverName", trimToNull(reqVO.getReceiverName()));
        payload.put("categoryCodes", normalizedCategoryCodes(reqVO));
        payload.put("description", reqVO.getDescription().trim());
        payload.put("emergencyAction", trimToNull(reqVO.getEmergencyAction()));
        payload.put("levelBasis", reqVO.getLevelBasis().trim());
        payload.put("idempotencyKey", reqVO.getIdempotencyKey());
        SignatureBusinessTime.bindRequest(payload);
        // signaturePassword is intentionally excluded from persisted hashes and canonical payloads.
        return DigestUtil.sha256Hex(JSON.toJSONString(payload));
    }

    private List<String> normalizedCategoryCodes(MesProEdhrDeviationCreateReqVO reqVO) {
        return reqVO.getCategoryCodes().stream().distinct().sorted().toList();
    }

    private String canonicalInitiationContent(MesProEdhrDeviationDO deviation) {
        Map<String, Object> content = new TreeMap<>();
        content.put("deviationId", deviation.getId());
        content.put("deviationCode", deviation.getDeviationCode());
        content.put("tenantId", deviation.getTenantId());
        if (deviation.getActiveOrderId() != null) content.put("activeOrderId", deviation.getActiveOrderId());
        content.put("batchExecutionId", deviation.getBatchExecutionId());
        content.put("batchExecutionCode", deviation.getBatchExecutionCode());
        content.put("workOrderId", deviation.getWorkOrderId());
        content.put("workOrderCode", deviation.getWorkOrderCode());
        content.put("batchCode", deviation.getBatchCode());
        content.put("level", deviation.getLevel());
        content.put("discoveryDepartmentId", deviation.getDiscoveryDepartmentId());
        content.put("discoveryDepartmentName", deviation.getDiscoveryDepartmentName());
        content.put("discovererId", deviation.getDiscovererId());
        content.put("discovererName", deviation.getDiscovererName());
        content.put("discoveredAt", deviation.getDiscoveredAt());
        content.put("discoveryLocation", deviation.getDiscoveryLocation());
        content.put("productName", deviation.getProductName());
        content.put("productSpecification", deviation.getProductSpecification());
        content.put("equipmentOrSystem", deviation.getEquipmentOrSystem());
        content.put("reportedAt", deviation.getReportedAt());
        content.put("receiverId", deviation.getReceiverId());
        content.put("receiverName", deviation.getReceiverName());
        content.put("categoryCodes", deviation.getCategoryCodesJson());
        content.put("description", deviation.getDescription());
        content.put("emergencyAction", deviation.getEmergencyAction());
        content.put("levelBasis", deviation.getLevelBasis());
        content.put("initiatorUserId", deviation.getInitiatorUserId());
        content.put("initiatorName", deviation.getInitiatorName());
        content.put("initiatedAt", deviation.getInitiatedAt());
        return JSON.toJSONString(content);
    }

    private void appendInitiationAudit(Long tenantId, MesProEdhrDeviationDO deviation,
                                       String canonicalContent, String contentHash) {
        Map<String, Object> before = new TreeMap<>();
        before.put("exists", false);
        before.put("batchExecutionId", deviation.getBatchExecutionId());
        before.put("activeOrderId", deviation.getActiveOrderId());
        Map<String, Object> after = new TreeMap<>();
        after.put("exists", true);
        after.put("deviationId", deviation.getId());
        after.put("deviationCode", deviation.getDeviationCode());
        after.put("batchExecutionId", deviation.getBatchExecutionId());
        after.put("activeOrderId", deviation.getActiveOrderId());
        after.put("level", deviation.getLevel());
        after.put("contentHash", contentHash);
        after.put("signatureId", deviation.getInitiatorSignatureId());
        after.put("canonicalContent", canonicalContent);
        var appended = gxpAuditService.append(GxpAuditCommand.builder()
                .operationId("edhr.deviation.create")
                .subjectId("MES_EDHR_DEVIATION:" + deviation.getId())
                .subjectVersion(String.valueOf(deviation.getVersion()))
                .reason("DEVIATION_INITIATION["
                        + String.join(",", JSON.parseArray(deviation.getCategoryCodesJson(), String.class))
                        + "]: " + deviation.getDescription())
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state("ABSENT").objectVersion("0").canonicalJson(JSON.toJSONString(before)).build())
                .afterState(GxpAuditStateEnvelope.builder()
                        .state("PRESENT").objectVersion(String.valueOf(deviation.getVersion()))
                        .canonicalJson(JSON.toJSONString(after)).build())
                .idempotencyKey("EDHR_DEVIATION_CREATE:" + DigestUtil.sha256Hex(
                        tenantId + "|" + deviation.getCreateIdempotencyKey()))
                .requestId("EDHR_DEVIATION_CREATE:" + deviation.getCreateIdempotencyKey())
                .source("MesProEdhrDeviationServiceImpl.create")
                .signatureRecordId(String.valueOf(deviation.getInitiatorSignatureId()))
                .signatureContentHash(contentHash)
                .build());
        if (appended == null || appended.eventId() == null || StrUtil.isBlank(appended.eventHash())) {
            throw exception(PRO_EDHR_DEVIATION_CREATE_FAILED);
        }
    }

    private MesProEdhrDeviationRespVO toResp(MesProEdhrDeviationDO deviation) {
        MesProEdhrNonconformanceReviewDO review = nonconformanceReviewMapper != null
                && deviation.getNonconformanceReviewId() != null
                ? nonconformanceReviewMapper.selectById(deviation.getNonconformanceReviewId()) : null;
        return toResp(deviation, review);
    }

    private MesProEdhrDeviationRespVO toResp(MesProEdhrDeviationDO deviation,
            MesProEdhrNonconformanceReviewDO review) {
        MesProEdhrDeviationRespVO response = new MesProEdhrDeviationRespVO()
                .setId(deviation.getId())
                .setVersion(deviation.getVersion()).setReceiverId(deviation.getReceiverId())
                .setDeviationCode(deviation.getDeviationCode())
                .setActiveOrderId(deviation.getActiveOrderId()).setWorkOrderCode(deviation.getWorkOrderCode())
                .setBatchExecutionId(deviation.getBatchExecutionId())
                .setBatchExecutionCode(deviation.getBatchExecutionCode())
                .setBatchCode(deviation.getBatchCode())
                .setLevel(deviation.getLevel())
                .setStatus(deviation.getStatus())
                .setDescription(deviation.getDescription())
                .setDiscoveryDepartmentName(deviation.getDiscoveryDepartmentName())
                .setDiscovererName(deviation.getDiscovererName())
                .setDiscoveredAt(deviation.getDiscoveredAt())
                .setDiscoveryLocation(deviation.getDiscoveryLocation())
                .setProductName(deviation.getProductName())
                .setProductSpecification(deviation.getProductSpecification())
                .setEquipmentOrSystem(deviation.getEquipmentOrSystem())
                .setReportedAt(deviation.getReportedAt())
                .setReceiverName(deviation.getReceiverName())
                .setCategoryCodesJson(deviation.getCategoryCodesJson())
                .setEmergencyAction(deviation.getEmergencyAction())
                .setLevelBasis(deviation.getLevelBasis())
                .setCloseReason(deviation.getCloseReason())
                .setClosedAt(deviation.getClosedAt())
                .setClosedBy(deviation.getClosedBy()).setClosedContentVersion(deviation.getClosedContentVersion())
                .setClosedContentHash(deviation.getClosedContentHash()).setClosedSignatureIdsJson(deviation.getClosedSignatureIdsJson())
                .setNonconformanceReviewId(deviation.getNonconformanceReviewId())
                .setInitiatedAt(deviation.getInitiatedAt())
                .setInitiatorSignatureId(deviation.getInitiatorSignatureId())
                .setInitiatorContentHash(deviation.getInitiatorContentHash());
        if (review != null) {
            response.setNonconformanceReviewCode(review.getReviewCode())
                    .setNonconformanceReviewStatus(review.getReviewStatus())
                    .setNonconformanceDisposition(review.getDisposition())
                    .setNonconformanceClosedAt(review.getClosedAt());
        }
        return response;
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /** Keep internal record context in server diagnostics, while formatting only business details for users. */
    private static cn.iocoder.yudao.framework.common.exception.ServiceException readableBusinessFailure(
            cn.iocoder.yudao.framework.common.exception.ErrorCode errorCode, Object[] businessDetails,
            Object... diagnosticContext) {
        org.slf4j.LoggerFactory.getLogger(MesProEdhrDeviationServiceImpl.class).warn("Business operation rejected, code={}, context={}",
                errorCode.getCode(), java.util.Arrays.toString(diagnosticContext));
        return cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(errorCode, businessDetails);
    }
}
