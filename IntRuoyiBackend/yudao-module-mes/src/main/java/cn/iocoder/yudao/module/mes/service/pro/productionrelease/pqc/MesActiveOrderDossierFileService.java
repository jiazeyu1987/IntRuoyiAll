package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDossierFileDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderDossierFileMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrOperationAuditCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrOperationAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_DOSSIER_FILE_BLOCKED;

/**
 * 活跃订单资料文件服务。
 *
 * 资料文件是订单详情和 PQC 生产放行申请的业务资料，不属于 P2 正式批次。
 */
@Service
@RequiredArgsConstructor
public class MesActiveOrderDossierFileService {
    @Resource private cn.iocoder.yudao.module.system.api.permission.PermissionApi permissionApi;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess packagingAccess;

    @jakarta.annotation.Resource private MesPqcReleaseCorrectionService correctionService;


    private static final Set<String> CATEGORY_KEYS = Set.of(
            "INCOMING_INSPECTION_FILE", "STERILIZATION_FILE", "FINISHED_PRODUCT_FILE", "OTHER_FILE");
    private static final List<CategoryDefinition> CATEGORY_DEFINITIONS = List.of(
            new CategoryDefinition("INCOMING_INSPECTION_FILE", "来料检文件"),
            new CategoryDefinition("STERILIZATION_FILE", "灭菌文件"),
            new CategoryDefinition("FINISHED_PRODUCT_FILE", "成品检文件"),
            new CategoryDefinition("OTHER_FILE", "其他文件"));

    private final MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProcessPoolActiveOrderDossierFileMapper dossierFileMapper;
    private final MesProEdhrNonconformanceReviewMapper nonconformanceReviewMapper;
    private final AdminUserApi adminUserApi;
    private final MesProEdhrOperationAuditService operationAuditService;

    @Resource private MesDossierUploadStagingService staging;
    @Resource private org.springframework.transaction.PlatformTransactionManager transactions;
    @Resource
    private GxpAuditService gxpAuditService;
    @Resource private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrBatchLifecycleGuard lifecycleGuard;
    @Resource
    private MesActiveOrderDossierReadScopeService dossierReadScopeService;
    @Resource
    private MesActiveOrderDossierCompletionService dossierCompletionService;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService nonconformanceReviewService;

    @Transactional(readOnly = true)
    public Result list(Long actorUserId, Query query) {
        if (query == null) {
            throw ServiceExceptionUtil.invalidParamException("资料文件查询参数为空。");
        }
        ResolvedContext context = resolveContext(actorUserId, query.activeOrderId(), query.applicationId());
        return listResolved(context.activeOrder().getId(), context.application() == null ? null : context.application().getId());
    }

    @Transactional(readOnly = true)
    public Result listForBatchScope(Long actorUserId, Long batchExecutionId, Long activeOrderId) {
        var context = dossierReadScopeService.requireBatch(actorUserId, batchExecutionId, activeOrderId);
        return listResolved(context.activeOrder().getId(), context.application().getId());
    }

    @Transactional(readOnly = true)
    public Result listForNonconformanceReview(Long reviewId) {
        Long activeOrderId = nonconformanceReviewService.requireReviewActiveOrder(reviewId);
        Result result = listResolved(activeOrderId, null, true);
        return new Result(result.activeOrderId(), result.applicationId(), result.categories(), java.util.List.of());
    }

    private Result listResolved(Long activeOrderId, Long applicationId) {
        return listResolved(activeOrderId, applicationId, false);
    }

    private Result listResolved(Long activeOrderId, Long applicationId, boolean reviewReadOnly) {
        List<MesProcessPoolActiveOrderDossierFileDO> rows = dossierFileMapper
                .selectListByActiveOrderId(activeOrderId);
        Map<String, List<MesProcessPoolActiveOrderDossierFileDO>> rowsByCategory = new LinkedHashMap<>();
        for (MesProcessPoolActiveOrderDossierFileDO row : rows) {
            validateDossierRow(row);
            if (!Objects.equals(row.getActiveOrderId(), activeOrderId)) {
                throw new IllegalStateException("活跃订单资料文件归属与查询订单不一致：" + row.getId());
            }
            rowsByCategory.computeIfAbsent(row.getCategoryKey(), ignored -> new java.util.ArrayList<>()).add(row);
        }
        List<CategoryFiles> categories = CATEGORY_DEFINITIONS.stream()
                .map(category -> new CategoryFiles(category.key(), category.label(),
                        rowsByCategory.getOrDefault(category.key(), List.of()).stream()
                                .map(MesActiveOrderDossierFileService::toFileItem)
                                .toList()))
                .toList();
        return new Result(activeOrderId, applicationId, categories,
                reviewReadOnly ? java.util.List.of() : attachmentUploads.editable(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId(), activeOrderId));
    }

    @Transactional(readOnly = true)
    public MesProcessPoolActiveOrderDossierFileDO requireReadableReviewFile(Long reviewId, Long fileId) {
        Long activeOrderId = nonconformanceReviewService.requireReviewActiveOrder(reviewId);
        if (fileId == null || fileId <= 0) throw dossierFileBlocked("缺少资料文件编号。");
        var rows = dossierFileMapper.selectListByFileId(fileId);
        if (rows == null || rows.size() != 1) throw dossierFileBlocked("资料文件归属不唯一或不存在。");
        var row = rows.get(0);
        validateDossierRow(row);
        if (!Objects.equals(row.getFileId(), fileId) || !Objects.equals(row.getActiveOrderId(), activeOrderId)
                || !Objects.equals(row.getTenantId(), cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId())) {
            throw dossierFileBlocked("资料文件不属于本评审关联订单。");
        }
        return row;
    }

    @Transactional(readOnly = true)
    public MesProcessPoolActiveOrderDossierFileDO requireReadableFile(Long actorUserId, Long fileId) {
        if (fileId == null || fileId <= 0) {
            throw ServiceExceptionUtil.invalidParamException("缺少资料文件编号，不能预览。");
        }
        List<MesProcessPoolActiveOrderDossierFileDO> rows = dossierFileMapper.selectListByFileId(fileId);
        if (rows == null || rows.size() != 1) {
            throw dossierFileBlocked("资料文件归属不唯一或不存在，不能预览：" + fileId);
        }
        MesProcessPoolActiveOrderDossierFileDO row = rows.get(0);
        validateDossierRow(row);
        dossierReadScopeService.requirePreview(actorUserId, row);
        return row;
    }

    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public FileItem upload(Long actorUserId, UploadCommand command) {
        if (command == null) {
            throw ServiceExceptionUtil.invalidParamException("资料文件上传参数为空。");
        }
        CategoryDefinition category = requireCategory(command.categoryKey());
        if (command.content() == null || command.content().length == 0) {
            throw ServiceExceptionUtil.invalidParamException("上传文件内容为空，不能写入资料文件。");
        }
        String fileName = StrUtil.trim(command.fileName());
        if (StrUtil.isBlank(fileName)) {
            throw ServiceExceptionUtil.invalidParamException("上传文件缺少文件名，不能写入资料文件。");
        }
        String contentType = StrUtil.trim(command.contentType());
        if (StrUtil.isBlank(contentType)) {
            throw ServiceExceptionUtil.invalidParamException("上传文件缺少文件类型，不能写入资料文件。");
        }
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactions);
        var checked = tx.execute(status -> requireUploadContext(actorUserId, command, null));
        var staged = staging.upload(actorUserId, command.activeOrderId(), category.key(), fileName, contentType, command.content());
        // 绑定可能等待同单上一份附件提交。汇总刷新必须读到等待结束后的版本。
        tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
        return tx.execute(status -> bindUpload(actorUserId, command, category, staged, checked.activeOrder().getId()));
    }

    private ResolvedContext requireUploadContext(Long actorUserId, UploadCommand command, Long checkedOrderId) {
        gxpAuditService.acquireLedgerLock();
        // 预检先鉴权；暂存后先锁定已授权的订单，再重新核对申请、任务及当前权限。
        var locked = checkedOrderId == null ? null : activeOrderMapper.selectByIdForUpdate(checkedOrderId);
        var authorized = dossierReadScopeService.requireMutation(actorUserId, command.activeOrderId(), command.applicationId(), false, command.categoryKey());
        if (checkedOrderId == null) locked = activeOrderMapper.selectByIdForUpdate(authorized.activeOrder().getId());
        if (locked == null || !Objects.equals(locked.getId(), authorized.activeOrder().getId()))
            throw dossierFileBlocked("活跃订单不存在或已变化，请重新加载");
        ResolvedContext context = new ResolvedContext(locked, authorized.application());
        if (attachmentUploads.isAssigned(actorUserId, command.activeOrderId(), command.categoryKey())
                && command.workTaskId() == null)
            throw dossierFileBlocked("请通过对应的报告上传任务选择文件，不能省略上传任务编号。");
        if (command.workTaskId() != null) dossierCompletionService.validateCompletionUpload(actorUserId,
                command.workTaskId(), command.activeOrderId(), command.categoryKey());
        assertMutable(context.activeOrder());
        if (context.application() != null && context.application().getBatchExecutionId() != null) {
            if (command.workTaskId() != null && attachmentUploads.validateUpload(actorUserId, command.workTaskId(), command.activeOrderId(), command.categoryKey()))
                lifecycleGuard.requireAssignedDossierMutable(context.application().getBatchExecutionId());
            else if (!correctionService.requireMarketCorrectionMutation(actorUserId, context.activeOrder().getId(), context.application().getId()))
                lifecycleGuard.requireDossierMutable(context.application().getBatchExecutionId());
        }
        return context;
    }

    private FileItem bindUpload(Long actorUserId, UploadCommand command, CategoryDefinition category,
            MesDossierUploadStagingService.Staged staged, Long checkedOrderId) {
        ResolvedContext context = requireUploadContext(actorUserId, command, checkedOrderId);
        String operatorName = resolveOperatorName(actorUserId);
        FileDO file = staged.file();
        validateStoredFile(file.getId(), file, command.content());
        staging.bind(staged, actorUserId, command.activeOrderId());
        LocalDateTime operatedAt = LocalDateTime.now();
        MesProcessPoolActiveOrderDossierFileDO row = MesProcessPoolActiveOrderDossierFileDO.builder()
                .activeOrderId(context.activeOrder().getId())
                .applicationId(context.application() == null ? null : context.application().getId())
                .categoryKey(category.key())
                .fileId(file.getId())
                .fileUrl(file.getUrl())
                .storageConfigId(file.getConfigId())
                .storagePath(file.getPath())
                .fileName(file.getName())
                .contentType(file.getType())
                .fileSize(file.getSize())
                .sha256(DigestUtil.sha256Hex(command.content()))
                .operatorId(actorUserId)
                .operatorName(operatorName)
                .operatedAt(operatedAt)
                .build();
        if (dossierFileMapper.insert(row) != 1 || row.getId() == null)
            throw new IllegalStateException("资料文件关系写入失败，不能确认上传成功。");
        advanceManifest(context.activeOrder());
        recordDossierOperation("DOSSIER_UPLOAD", "活跃订单资料上传", actorUserId, operatorName, row, null, row.getSha256(),
                operatedAt);
        appendDossierGxpAudit("mes.dossier.upload", "ABSENT", "PRESENT", row, null, row.getSha256(), operatedAt);
        dossierCompletionService.completeUploadedCategory(actorUserId, row.getActiveOrderId(), row.getCategoryKey(), row.getId(), command.workTaskId());
        return toFileItem(row);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long actorUserId, DeleteCommand command) {
        if (command == null) {
            throw ServiceExceptionUtil.invalidParamException("资料文件删除参数为空。");
        }
        CategoryDefinition category = requireCategory(command.categoryKey());
        if (command.attachmentId() == null || command.attachmentId() <= 0) {
            throw ServiceExceptionUtil.invalidParamException("缺少资料文件编号，不能删除。");
        }
        gxpAuditService.acquireLedgerLock();
        var authorized = dossierReadScopeService.requireMutation(actorUserId, command.activeOrderId(), command.applicationId(), true, command.categoryKey());
        ResolvedContext context = new ResolvedContext(activeOrderMapper.selectByIdForUpdate(authorized.activeOrder().getId()), authorized.application());
        if (context.activeOrder() == null) throw dossierFileBlocked("活跃订单已不存在，请重新加载");
        assertMutable(context.activeOrder());
        if (context.application() != null && context.application().getBatchExecutionId() != null) {
            if (attachmentUploads.isAssigned(actorUserId, command.activeOrderId(), command.categoryKey()))
                lifecycleGuard.requireAssignedDossierMutable(context.application().getBatchExecutionId());
            else if (!correctionService.requireMarketCorrectionMutation(actorUserId, context.activeOrder().getId(), context.application().getId()))
                lifecycleGuard.requireDossierMutable(context.application().getBatchExecutionId());
        }
        MesProcessPoolActiveOrderDossierFileDO row = dossierFileMapper.selectById(command.attachmentId());
        if (row == null) {
            throw dossierFileBlocked("要删除的资料文件不存在：" + command.attachmentId());
        }
        if (!Objects.equals(row.getActiveOrderId(), context.activeOrder().getId())
                || !Objects.equals(row.getCategoryKey(), category.key())
                || row.getFileId() == null) {
            throw dossierFileBlocked("资料文件不属于当前活跃订单和资料页签，不能删除。");
        }
        String operatorName = resolveOperatorName(actorUserId);
        int deleted = dossierFileMapper.deleteById(row.getId());
        if (deleted != 1) {
            throw new IllegalStateException("删除资料文件关系失败，不能确认删除成功：" + row.getId());
        }
        dossierCompletionService.reopenDeletedAttachment(actorUserId, row.getActiveOrderId(), row.getCategoryKey(), row.getId());
        // Logical removal is atomic with the audits. Retain the immutable object for signed history.
        advanceManifest(context.activeOrder());
        recordDossierOperation("DOSSIER_DELETE", "活跃订单资料删除", actorUserId, operatorName, row, row.getSha256(), null,
                LocalDateTime.now());
        appendDossierGxpAudit("mes.dossier.delete", "PRESENT", "ABSENT", row, row.getSha256(), null,
                LocalDateTime.now());
    }

    private void advanceManifest(MesProcessPoolActiveOrderDO order) {
        if (order.getDossierRevision() == null || activeOrderMapper.advanceDossierRevision(order.getId(), order.getDossierRevision()) != 1)
            throw new IllegalStateException("资料集合已变更，请重新加载");
    }

    private ResolvedContext resolveContext(Long actorUserId, Long activeOrderId, Long applicationId) {
        if (actorUserId == null) {
            throw dossierFileBlocked("当前登录用户为空，不能读取资料文件。");
        }
        if (activeOrderId == null || activeOrderId <= 0) {
            throw ServiceExceptionUtil.invalidParamException("缺少活跃订单ID，不能读取资料文件。");
        }
        MesProcessPoolActiveOrderReleaseApplicationDO application = null;
        if (applicationId != null) {
            application = applicationMapper.selectById(applicationId);
            if (application == null) {
                throw dossierFileBlocked("PQC生产放行申请不存在：" + applicationId);
            }
            if (!Objects.equals(application.getActiveOrderId(), activeOrderId)) {
                throw dossierFileBlocked("PQC生产放行申请与当前活跃订单不一致，不能读取资料文件。");
            }
        }
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectById(activeOrderId);
        if (activeOrder == null) {
            throw dossierFileBlocked("活跃订单不存在：" + activeOrderId);
        }
        if (applicationId == null && !(Objects.equals(activeOrder.getLeaderUserId(), actorUserId) || packagingAccess.canAccess(actorUserId, activeOrder)
                || cn.iocoder.yudao.module.mes.service.pro.inprocess.MesInProcessOrderReadScope.canRead(permissionApi, actorUserId, activeOrder))
                && !dossierCompletionService.hasAssignment(actorUserId, activeOrderId)) {
            throw dossierFileBlocked("当前用户不是该活跃订单生产组长，不能读取资料文件。");
        }
        return new ResolvedContext(activeOrder, application);
    }

    private void assertMutable(MesProcessPoolActiveOrderDO activeOrder) {
        nonconformanceReviewService.ensureWorkOrderNotFrozen(activeOrder.getWorkOrderId(), "活跃订单资料维护");
        Long pendingReviews = nonconformanceReviewMapper.selectPendingCountByWorkOrderId(activeOrder.getWorkOrderId());
        if (pendingReviews == null || pendingReviews > 0 || Set.of("FROZEN", "VOIDED", "CLOSED").contains(
                activeOrder.getBusinessStatus() == null ? "" : activeOrder.getBusinessStatus())) {
            throw dossierFileBlocked("活跃订单已冻结、关闭或作废，资料文件仅可查看。");
        }
        if ("RELEASED".equals(activeOrder.getBusinessStatus())) {
            throw dossierFileBlocked("活跃订单已上市放行，资料文件仅可查看，不能上传或删除。");
        }
        MesProcessPoolActiveOrderReleaseApplicationDO latestApplication =
                applicationMapper.selectLatestByActiveOrderId(activeOrder.getId());
        if (latestApplication == null) {
            return;
        }
        String applicationStatus = latestApplication.getApplicationStatus();
        if (MesReleaseFlowStatus.RELEASED.equals(applicationStatus)) {
            throw dossierFileBlocked("活跃订单已上市放行，资料文件仅可查看，不能上传或删除。");
        }
        if (!MesReleaseFlowStatus.PQC_RELEASE_REJECTED.equals(applicationStatus)) {
            return;
        }
        var review = nonconformanceReviewMapper.selectLatestBySource("PQC_RELEASE", latestApplication.getId());
        if (review != null && "closed".equals(review.getReviewStatus())
                && "void".equals(review.getDisposition())) {
            throw dossierFileBlocked("活跃订单已作废，资料文件仅可查看，不能上传或删除。");
        }
    }

    private static void validateDossierRow(MesProcessPoolActiveOrderDossierFileDO row) {
        if (row == null || row.getId() == null || row.getId() <= 0
                || row.getActiveOrderId() == null || row.getActiveOrderId() <= 0
                || row.getFileId() == null || row.getFileId() <= 0
                || row.getTenantId() == null || row.getTenantId() <= 0
                || StrUtil.isBlank(row.getCategoryKey())) {
            throw new IllegalStateException("活跃订单资料文件记录不完整，不能返回资料文件。");
        }
        if (!CATEGORY_KEYS.contains(row.getCategoryKey())) {
            throw new IllegalStateException("活跃订单资料文件类型未配置：" + row.getCategoryKey());
        }
        if (StrUtil.isBlank(row.getFileUrl()) || row.getStorageConfigId() == null
                || StrUtil.isBlank(row.getStoragePath()) || StrUtil.isBlank(row.getFileName())
                || StrUtil.isBlank(row.getContentType()) || row.getFileSize() == null
                || row.getFileSize() < 0 || StrUtil.isBlank(row.getSha256())
                || row.getOperatorId() == null || StrUtil.isBlank(row.getOperatorName())
                || row.getOperatedAt() == null) {
            throw new IllegalStateException("活跃订单资料文件元数据不完整，不能返回资料文件：" + row.getId());
        }
    }

    private String resolveOperatorName(Long actorUserId) {
        AdminUserRespDTO user = adminUserApi.getUser(actorUserId);
        if (user == null || StrUtil.isBlank(user.getNickname())) {
            throw dossierFileBlocked("上传用户不存在有效名称，不能登记资料文件：" + actorUserId);
        }
        return StrUtil.trim(user.getNickname());
    }

    private static void validateStoredFile(Long requestedFileId, FileDO file, byte[] content) {
        if (file == null || file.getId() == null || !Objects.equals(file.getId(), requestedFileId)
                || StrUtil.isBlank(file.getUrl()) || file.getConfigId() == null
                || StrUtil.isBlank(file.getPath()) || StrUtil.isBlank(file.getName())
                || StrUtil.isBlank(file.getType()) || file.getSize() == null
                || file.getSize() < 0 || file.getSize() != content.length) {
            throw new IllegalStateException("文件服务返回的资料文件元数据不完整，不能登记资料文件：" + requestedFileId);
        }
    }



    private void recordDossierOperation(String operationType, String actionName, Long actorUserId, String operatorName,
                                        MesProcessPoolActiveOrderDossierFileDO row, String beforeHash,
                                        String afterHash, LocalDateTime operatedAt) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("activeOrderId", row.getActiveOrderId());
        metadata.put("applicationId", row.getApplicationId());
        metadata.put("dossierFileId", row.getId());
        metadata.put("categoryKey", row.getCategoryKey());
        metadata.put("fileId", row.getFileId());
        metadata.put("fileName", row.getFileName());
        metadata.put("sha256", row.getSha256());
        operationAuditService.recordInCallerTransaction(new MesProEdhrOperationAuditCommand()
                .setRequestId("active-order-dossier-" + operationType.toLowerCase() + "-" + row.getId())
                .setObjectType("ACTIVE_ORDER_DOSSIER_FILE")
                .setObjectId(String.valueOf(row.getId()))
                .setRecordCategory("ACTIVE_ORDER_DOSSIER")
                .setOperationType(operationType)
                .setActionName(actionName)
                .setActorUserId(actorUserId)
                .setActorUsername(operatorName)
                .setPermissionCode("mes:pro:process-pool-team:active-order-dossier")
                .setPermissionDecision("ALLOW")
                .setResultStatus("SUCCESS")
                .setBeforeSummaryHash(beforeHash)
                .setAfterSummaryHash(afterHash)
                .setMetadataJson(JsonUtils.toJsonString(metadata))
                .setOccurredAt(operatedAt));
    }

    private void appendDossierGxpAudit(String operationId, String beforeState, String afterState,
                                       MesProcessPoolActiveOrderDossierFileDO row,
                                       String beforeHash, String afterHash, LocalDateTime operatedAt) {
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("dossierFileId", row.getId());
        before.put("activeOrderId", row.getActiveOrderId());
        before.put("applicationId", row.getApplicationId());
        before.put("categoryKey", row.getCategoryKey());
        before.put("fileId", row.getFileId());
        before.put("fileName", row.getFileName());
        before.put("sha256", beforeHash);
        Map<String, Object> after = new LinkedHashMap<>(before);
        after.put("sha256", afterHash);
        after.put("operatedAt", operatedAt);
        List<GxpAuditRelation> links = new java.util.ArrayList<>();
        links.add(new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER",
                String.valueOf(row.getActiveOrderId()), null, null));
        links.add(new GxpAuditRelation("SOURCE", "DOSSIER_ATTACHMENT",
                String.valueOf(row.getId()), null, afterHash == null ? beforeHash : afterHash));
        if (row.getApplicationId() != null) {
            links.add(new GxpAuditRelation("SOURCE", "RELEASE_APPLICATION",
                    String.valueOf(row.getApplicationId()), null, null));
        }
        boolean upload = "mes.dossier.upload".equals(operationId);
        gxpAuditService.append(GxpAuditCommand.builder()
                .eventSchemaVersion(2)
                .operationId(operationId)
                .subjectId("ACTIVE_ORDER_DOSSIER_FILE:" + row.getId())
                .subjectVersion(String.valueOf(row.getId()))
                .reason("活跃订单资料文件已完成正式登记变更")
                .reasonCode(upload ? "MES_DOSSIER_UPLOAD" : "MES_DOSSIER_DELETE")
                .reasonSource("SYSTEM")
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state(beforeState)
                        .canonicalJson(JsonUtils.toJsonString(before))
                        .build())
                .afterState(GxpAuditStateEnvelope.builder()
                        .state(afterState)
                        .canonicalJson(JsonUtils.toJsonString(after))
                        .build())
                .idempotencyKey((upload ? "DOSSIER_UPLOAD:" : "DOSSIER_DELETE:")
                        + row.getId() + (upload ? "" : ":" + beforeHash))
                .requestId("MES-DOSSIER:" + row.getId() + ":" + operationId)
                .resultStatus("SUCCESS")
                .sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc."
                        + "MesActiveOrderDossierFileService#" + (upload ? "upload" : "delete"))
                .links(links)
                .evidences(List.of(new GxpAuditEvidence("FORMAL_DOSSIER_ATTACHMENT",
                        String.valueOf(row.getId()), null, afterHash == null ? beforeHash : afterHash, "DOSSIER")))
                .build());
    }

    private static CategoryDefinition requireCategory(String categoryKey) {
        return CATEGORY_DEFINITIONS.stream()
                .filter(category -> category.key().equals(categoryKey))
                .findFirst()
                .orElseThrow(() -> ServiceExceptionUtil.invalidParamException("未知资料文件类型：" + categoryKey));
    }

    private static ServiceException dossierFileBlocked(String reason) {
        return ServiceExceptionUtil.exception(PRO_PROCESS_POOL_ACTIVE_ORDER_DOSSIER_FILE_BLOCKED, reason);
    }

    private static FileItem toFileItem(MesProcessPoolActiveOrderDossierFileDO row) {
        return new FileItem(row.getId(), row.getFileId(), row.getFileName(), row.getFileUrl(),
                row.getContentType(), row.getFileSize(), row.getSha256(), row.getOperatorId(),
                row.getOperatorName(), row.getOperatedAt());
    }

    public record Query(Long activeOrderId, Long applicationId) {
    }

    public record UploadCommand(Long activeOrderId, Long applicationId, String categoryKey,
                                String fileName, String contentType, byte[] content, Long workTaskId) {
        public UploadCommand(Long activeOrderId, Long applicationId, String categoryKey,
                             String fileName, String contentType, byte[] content) {
            this(activeOrderId, applicationId, categoryKey, fileName, contentType, content, null);
        }
    }

    public record DeleteCommand(Long activeOrderId, Long applicationId, String categoryKey, Long attachmentId) {
    }

    @jakarta.annotation.Resource private MesReleaseAttachmentUploadService attachmentUploads;

    public record Result(Long activeOrderId, Long applicationId, List<CategoryFiles> categories, List<MesReleaseAttachmentUploadService.Duty> uploadTasks) {
    }

    public record CategoryFiles(String key, String label, List<FileItem> files) {
    }

    public record FileItem(Long attachmentId, Long fileId, String fileName, String fileUrl,
                           String contentType, Long fileSize, String sha256, Long operatorId,
                           String operatorName, LocalDateTime operatedAt) {
    }

    private record CategoryDefinition(String key, String label) {
    }

    private record ResolvedContext(MesProcessPoolActiveOrderDO activeOrder,
                                   MesProcessPoolActiveOrderReleaseApplicationDO application) {
    }
}
