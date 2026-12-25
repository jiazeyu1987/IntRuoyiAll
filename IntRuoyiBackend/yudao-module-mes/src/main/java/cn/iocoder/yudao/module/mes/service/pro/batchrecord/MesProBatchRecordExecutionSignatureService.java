package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.system.service.signature.SignatureCredentialPolicy;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageService;
import cn.iocoder.yudao.module.signature.api.dto.AuthenticatedSignatureRequest;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureTransactionExecutor;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner;
import cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService;
import java.time.Clock;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionSignatureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamEmployeeProfileDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionSignatureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamEmployeeProfileMapper;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.AuthorizedSignatureIdentity;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.PostDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.dept.PostService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED;

@Service
public class MesProBatchRecordExecutionSignatureService {

    public static final String ACTION_SUBMIT = "SUBMIT";
    public static final String ACTION_APPROVE = "APPROVE";
    public static final String ACTION_REVIEW_APPROVE = "REVIEW_APPROVE";
    public static final String ACTION_REJECT = "REJECT";
    public static final String ACTION_ARCHIVE_SEAL = "ARCHIVE_SEAL";
    public static final String ACTION_FIELD_CHANGE = "FIELD_CHANGE";
    public static final String ACTION_PQC_PATROL_ROUND_CORRECTION = "PQC_PATROL_ROUND_CORRECTION";
    public static final String ACTION_FORM_REVIEW = "FORM_REVIEW";
    public static final String ACTION_PRODUCTION_SUBMIT = "PRODUCTION_SUBMIT";
    public static final String ACTION_PQC_SUBMIT = "PQC_SUBMIT";
    public static final String ACTION_RELEASE_SUBMIT = "RELEASE_SUBMIT";
    public static final String ACTION_PQC_RELEASE = "PQC_RELEASE";
    public static final String ACTION_MARKET_RELEASE_REJECT = "MARKET_RELEASE_REJECT";
    public static final String ACTION_MARKET_RELEASE = "MARKET_RELEASE";
    public static final String ACTION_TEAM_LEADER_REVIEW = "TEAM_LEADER_REVIEW";
    public static final String ACTION_BATCH_VOID_REQUEST = "BATCH_VOID_REQUEST";
    public static final String ACTION_BATCH_CLOSE = "BATCH_CLOSE";
    public static final String ACTION_QUALITY_REJECT = "QUALITY_REJECT";
    public static final String ACTION_NONCONFORMANCE_REJECT = "NONCONFORMANCE_REJECT";
    public static final String ACTION_SPECIAL_NODE_SKIP = "SPECIAL_NODE_SKIP";
    public static final String ACTION_ROUTE_FORM_OPTIONAL_SKIP = "ROUTE_FORM_OPTIONAL_SKIP";
    public static final String ACTION_QA_DISPOSITION = "QA_DISPOSITION";
    public static final String ACTION_NONCONFORMANCE_REVIEW_CREATE = "NONCONFORMANCE_REVIEW_CREATE";
    public static final String ACTION_DEVIATION_INITIATION = "DEVIATION_INITIATION";
    public static final String ACTION_DEVIATION_HANDLING_PREPARE = "DEVIATION_HANDLING_PREPARE";
    public static final String ACTION_DEVIATION_HANDLING_VERIFY = "DEVIATION_HANDLING_VERIFY";
    public static final String ACTION_DEVIATION_HANDLING_DEPARTMENT = "DEVIATION_HANDLING_DEPARTMENT";
    public static final String ACTION_DEVIATION_HANDLING_QA = "DEVIATION_HANDLING_QA";
    public static final String ACTION_DEVIATION_HANDLING_QUALITY = "DEVIATION_HANDLING_QUALITY";
    public static final String ACTION_DEVIATION_HANDLING_MANAGEMENT = "DEVIATION_HANDLING_MANAGEMENT";
    public static final String SIGNATURE_MODE_PASSWORD = "PASSWORD";
    public static final String SIGNATURE_MODE_DRAFT_SESSION = "DRAFT_SESSION";
    public static final String SIGNATURE_MODE_SIMULATION_SESSION = "SIMULATION_SESSION";
    public static final String SIGNATURE_TIME_MODE_SERVER = "SERVER_TIME";
    public static final String SIGNATURE_TIME_POLICY_VERSION = "EDHR_SIGNATURE_TIME_V1";
    public static final String DEFAULT_SIGNATURE_TIME_ZONE = "Asia/Shanghai";
    private static final String SNAPSHOT_STATUS_CAPTURED = "CAPTURED";
    private static final String SNAPSHOT_STATUS_CAPTURED_PARTIAL_ORG = "CAPTURED_PARTIAL_ORG";
    private static final String AUTHORIZATION_BASIS_FULL = "统一电子签名授权启用；系统角色/岗位快照已记录";
    private static final String AUTHORIZATION_BASIS_PARTIAL_ORG = "统一电子签名授权启用；组织快照缺少岗位/角色配置";
    private static final String AUTHORIZATION_BASIS_EMPLOYEE_PROFILE = "生产人员档案电子签名密码已验证";
    private static final String REVIEW_SOURCE_TYPE_PQC_TASK = "MES_PQC_INSPECTION_TASK";

    @Resource
    private AdminUserService adminUserService;
    @Resource
    private DeptService deptService;
    @Resource
    private PostService postService;
    @Resource
    private PermissionService permissionService;
    @Resource
    private RoleService roleService;
    @Resource
    private DccElectronicSignatureAuthorizationService authorizationService;
    @Resource
    private MesProBatchRecordExecutionSignatureMapper signatureMapper;
    @Resource
    private MesProcessPoolTeamEmployeeProfileMapper employeeProfileMapper;
    @Resource
    private PasswordEncoder passwordEncoder;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private ElectronicSignatureService electronicSignatureService;
    @Resource
    private GxpAuditService gxpAuditService;
    @Resource
    private MesSystemSignatureAuthenticator authentication;
    @Resource
    private SystemSignatureAuthenticationService systemSigners;
    @Resource
    private Clock clock;
    @Resource
    private DccElectronicSignatureImageService signatureImages;
    @Resource
    private ElectronicSignatureTransactionExecutor signatureWriter;
    @Resource
    private ElectronicSignatureVerifiedFactService signatureVerifier;
    @Resource
    private MesBatchRecordSignatureSubjectAdapter subjectAdapter;

    @Transactional(rollbackFor = Exception.class)
    public Long recordSubmitSignature(Long executionId, String password, String comment) {
        return recordSignature(executionId, password, comment, ACTION_SUBMIT);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordPqcSubmitSignature(Long actorId, Long pqcTaskId, String password, String comment) {
        if (actorId == null || pqcTaskId == null || pqcTaskId <= 0) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        AdminUserDO user = adminUserService.getUser(actorId);
        if (user == null || !authorizationService.isElectronicSignatureEnabled(actorId)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        // A corrected task can be filled again. Submission retries are deduplicated under the task lock
        // before signing; every new signing action must have its own evidence identity.
        String submissionSignatureKey = "PQC_SUBMISSION:" + java.util.UUID.randomUUID();
        return recordSignatureForSystemUser(actorId, user, 0L, password, comment, ACTION_PQC_SUBMIT,
                null, null, null, null, submissionSignatureKey, null, null,
                REVIEW_SOURCE_TYPE_PQC_TASK, pqcTaskId, "PQC检验任务", ACTION_PQC_SUBMIT, comment,
                null, null, null, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public ElectronicSignatureResult recordPqcProcessSignature(Long actorId, String password,
                                                                MesPqcProcessSignatureContext scope) {
        validatePqcSubmitSignature(actorId, password);
        String reason = "PQC工序" + scope.qaProcessId() + "正式提交，共" + scope.tasks().size() + "个检验任务";
        return signUnifiedSignature(actorId, password, reason, ACTION_PQC_SUBMIT, 0L, null, null, null, null,
                "PQC_SUBMISSION:" + java.util.UUID.randomUUID(), null, null,
                MesPqcProcessSignatureContext.SOURCE_TYPE, scope.qaProcessId(), "PQC检验工序", ACTION_PQC_SUBMIT,
                reason, null, null, scope.digest(), null, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordPqcReleaseSignature(Long actorId, Long executionId, Long releaseApplicationId,
                                          String password, String comment) {
        if (executionId == null || executionId <= 0) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        }
        if (releaseApplicationId == null || releaseApplicationId <= 0) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        }
        return signBusinessAction(actorId, executionId, password, comment, ACTION_PQC_RELEASE,
                "PQC_RELEASE_APPLICATION", releaseApplicationId, "PQC生产放行", null).signatureId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordMarketReleaseSignature(Long actorId, Long executionId, Long releaseTransactionId,
                                             String password, String comment) {
        if (executionId == null || executionId <= 0 || releaseTransactionId == null || releaseTransactionId <= 0) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        }
        return signBusinessAction(actorId, executionId, password, comment, ACTION_MARKET_RELEASE,
                "EDHR_MARKET_RELEASE", releaseTransactionId, "上市放行", null).signatureId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordBatchVoidRequestSignature(Long actorId, Long batchExecutionId, String password, String comment,
                                                String aggregateHash) {
        if (batchExecutionId == null || batchExecutionId <= 0) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        }
        return recordSignatureForActor(actorId, batchExecutionId, password, comment, ACTION_BATCH_VOID_REQUEST,
                null, null, null, null, null, null, null, "EDHR_BATCH_VOID", batchExecutionId,
                "eDHR批次作废", ACTION_BATCH_VOID_REQUEST, comment, null, null, aggregateHash, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordBatchActionSignature(Long actorId, Long batchExecutionId, String password, String comment,
                                           String actionType, String reviewSourceName, String aggregateHash) {
        if (batchExecutionId == null || batchExecutionId <= 0 || StrUtil.isBlank(actionType)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        }
        if (ACTION_NONCONFORMANCE_REJECT.equals(actionType) || ACTION_MARKET_RELEASE_REJECT.equals(actionType)) {
            return signBusinessAction(actorId, batchExecutionId, password, comment, actionType,
                    "EDHR_BATCH", batchExecutionId, reviewSourceName, aggregateHash).signatureId();
        }
        return recordSignatureForActor(actorId, batchExecutionId, password, comment, actionType,
                null, null, null, null, null, null, null, "EDHR_BATCH", batchExecutionId,
                reviewSourceName, actionType, comment, null, null, aggregateHash, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordQaDispositionSignature(Long actorId, Long reviewId, String password, String comment,
                                             String aggregateHash) {
        if (reviewId == null || reviewId <= 0) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        }
        return signBusinessAction(actorId, 0L, password, comment, ACTION_QA_DISPOSITION,
                "EDHR_NONCONFORMANCE_REVIEW", reviewId, "eDHR不合格评审处置", aggregateHash).signatureId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordNonconformanceReviewCreateSignature(Long actorId, Long reviewId, String password,
                                                          String comment, String aggregateHash) {
        if (reviewId == null || reviewId <= 0) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        }
        return signBusinessAction(actorId, 0L, password, comment, ACTION_NONCONFORMANCE_REVIEW_CREATE,
                "EDHR_NONCONFORMANCE_REVIEW", reviewId, "eDHR不合格评审创建", aggregateHash).signatureId();
    }

    // Deviation initiation can lock the receiver's user row before it writes the signature.
    public AuthenticatedSigner authenticateDeviation(Long actorId, String credential, String requestKey) {
        return authentication.authenticate(actorId, credential, requestKey);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordDeviationInitiationSignature(Long actorId, Long batchExecutionId,
                                                   Long deviationId, String deviationCode,
                                                   String batchExecutionCode, AuthenticatedSigner signer,
                                                   String contentHash) {
        if (batchExecutionId == null || batchExecutionId <= 0
                || deviationId == null || deviationId <= 0
                || StrUtil.isBlank(deviationCode) || StrUtil.isBlank(contentHash)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        }
        String intent = "发起偏差 " + deviationCode + "，批记录 " + batchExecutionCode;
        return signDeviation(actorId, signer, ACTION_DEVIATION_INITIATION, "EDHR_DEVIATION", deviationId,
                intent, ACTION_DEVIATION_INITIATION, intent, null, contentHash);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordActiveOrderDeviationInitiationSignature(Long actorId, Long activeOrderId,
            Long deviationId, String deviationCode, String workOrderCode, AuthenticatedSigner signer, String contentHash) {
        if (activeOrderId == null || activeOrderId <= 0 || deviationId == null || deviationId <= 0
                || StrUtil.isBlank(deviationCode) || StrUtil.isBlank(contentHash)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        }
        String intent = "发起偏差 " + deviationCode + "，活跃订单#" + activeOrderId + "，工单 " + workOrderCode;
        return signDeviation(actorId, signer, ACTION_DEVIATION_INITIATION, "EDHR_DEVIATION", deviationId,
                intent, ACTION_DEVIATION_INITIATION, intent, null, contentHash);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordDeviationHandlingSignature(Long actorId, Long deviationId, Long handlingId,
                                                 String deviationCode, String node, Integer contentVersion,
                                                 String contentHash, AuthenticatedSigner signer, String comment) {
        if (deviationId == null || deviationId <= 0 || handlingId == null || handlingId <= 0
                || StrUtil.isBlank(deviationCode) || StrUtil.isBlank(node)
                || contentVersion == null || contentVersion <= 0 || StrUtil.isBlank(contentHash)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        }
        String actionType = switch (node) {
            case "PREPARER" -> ACTION_DEVIATION_HANDLING_PREPARE;
            case "VERIFIER" -> ACTION_DEVIATION_HANDLING_VERIFY;
            case "DEPARTMENT_OWNER" -> ACTION_DEVIATION_HANDLING_DEPARTMENT;
            case "QA" -> ACTION_DEVIATION_HANDLING_QA;
            case "QUALITY_OWNER" -> ACTION_DEVIATION_HANDLING_QUALITY;
            case "MANAGEMENT_REP" -> ACTION_DEVIATION_HANDLING_MANAGEMENT;
            default -> throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        };
        String intent = "偏差 " + deviationCode + " 处理节点 " + node;
        return signDeviation(actorId, signer, actionType, "EDHR_DEVIATION_HANDLING", handlingId,
                intent, node, StrUtil.blankToDefault(StrUtil.trim(comment), intent), contentVersion.longValue(), contentHash);
    }

    private Long signDeviation(Long actorId, AuthenticatedSigner signer, String action, String source,
                               Long sourceId, String intent, String decision, String reason, Long version, String hash) {
        String subjectId = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, action,
                null, null, null, null, null, null, null, source, sourceId, intent, decision,
                version, version == null ? null : hash, hash, null);
        return writeSnapshot(actorId, signer, action, subjectId, source, sourceId, reason, hash).signatureId();
    }

    @Transactional(rollbackFor = Exception.class)
    public ElectronicSignatureResult recordReleaseSubmission(Long actorId, Long batchId, Long transactionId,
            String credential, String reason, String requestKey) {
        if (batchId == null || batchId <= 0 || transactionId == null || transactionId <= 0
                || StrUtil.hasBlank(reason, requestKey)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
        }
        String hash = DigestUtil.sha256Hex(JsonUtils.toJsonString(List.of(
                ACTION_RELEASE_SUBMIT, batchId, transactionId, actorId, reason, requestKey)));
        return signBusinessAction(actorId, batchId, credential, reason, ACTION_RELEASE_SUBMIT,
                "EDHR_RELEASE_TRANSACTION", transactionId, "负责人提交放行申请", hash);
    }

    private ElectronicSignatureResult signBusinessAction(Long actorId, Long executionId, String credential,
            String opinion, String action, String source, Long sourceId, String title, String hash) {
        String subjectId = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(executionId, action,
                null, null, null, null, null, null, null, source, sourceId, title, action, null, null, hash, null);
        if (ACTION_PQC_RELEASE.equals(action)) {
            subjectId = MesBatchRecordSignatureSubjectAdapter.withOpinionSource(subjectId, opinion);
        }
        String reason = StrUtil.blankToDefault(StrUtil.trim(opinion), action);
        var signer = authentication.authenticate(actorId, credential, subjectId);
        return writeSnapshot(actorId, signer, action, subjectId, source, sourceId, reason, hash);
    }

    private ElectronicSignatureResult writeSnapshot(Long actorId, AuthenticatedSigner signer, String action,
            String subjectId, String source, Long sourceId, String reason, String hash) {
        if (signer == null || !AuthorizedSignatureIdentity.SYSTEM_USER.equals(signer.domain())
                || !signer.actorId().equals(actorId) || !signer.operatorId().equals(actorId)
                || !signer.tenantId().equals(TenantContextHolder.getRequiredTenantId())
                || !actorId.equals(SecurityFrameworkUtils.getLoginUserId())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        gxpAuditService.assertLedgerLockHeld();
        systemSigners.lockAndRevalidate(signer, clock.instant());
        authorizationService.validateElectronicSignatureEnabledLocked(actorId);
        var user = adminUserApi.getUser(actorId);
        if (user == null || StrUtil.isBlank(user.getNickname())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        var image = signatureImages.requireActiveSnapshotLocked(actorId);
        // Only the frozen version and file metadata belong in the signed content, never the image bytes.
        var captured = JsonUtils.parseTree(JsonUtils.toJsonString(Map.of("state", "CAPTURED", "snapshot", Map.of(
                "imageId", image.getImageId().toString(), "versionNo", image.getVersionNo().toString(),
                "fileId", image.getFileId().toString(), "fileUrl", image.getFileUrl(), "sha256", image.getSha256(),
                "contentType", image.getContentType(), "fileSize", image.getFileSize().toString(),
                "imageStatus", image.getImageStatus(), "verifiedStatus", image.getVerifiedStatus()))));
        String subjectVersion = MesBatchRecordSignatureSubjectAdapter.subjectVersion(subjectId);
        String subjectType = MesBatchRecordSignatureSubjectAdapter.SUBJECT_TYPE;
        var command = new ElectronicSignatureCommand(subjectAdapter.moduleCode(), action, subjectType, subjectId,
                subjectVersion, null, reason, "MES|" + actorId + "|" + action + "|" + DigestUtil.sha256Hex(subjectId),
                null, null);
        var subject = subjectAdapter.loadAndAuthorize(new SignatureSubjectCommand(actorId, command.moduleCode(),
                action, subjectType, subjectId, subjectVersion, reason));
        var definition = subjectAdapter.supportedActions().stream()
                .filter(item -> item.actionCode().equals(action)).findFirst().orElseThrow();
        Map<String, String> key = new java.util.LinkedHashMap<>();
        key.put("source", source);
        key.put("id", sourceId.toString());
        if (hash != null) key.put("contentHash", hash);
        var stableKey = JsonUtils.parseTree(JsonUtils.toJsonString(key));
        var request = new AuthenticatedSignatureRequest(command, subject, definition, stableKey, user.getNickname(), captured);
        var signed = signatureWriter.executeAuthenticated(request, signer);
        MesSignatureContentProtocol.parseVerifiedContent(signatureVerifier.requireVerifiedFact(signed.signatureId()),
                signer.tenantId());
        signatureImages.markReferencedLocked(actorId, image.getImageId());
        return signed;
    }

    public void validatePqcSubmitSignature(Long actorId, String password) {
        if (actorId == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        AdminUserDO user = adminUserService.getUser(actorId);
        if (user == null || !authorizationService.isElectronicSignatureEnabled(actorId)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        adminUserApi.reauthenticateForSignature(actorId, password);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordTeamLeaderReviewSignature(Long actorId, String password, String comment) {
        return recordTeamLeaderReviewSignature(actorId, password, comment, null, null, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordTeamLeaderReviewSignature(Long actorId, String password, String comment,
                                                String reviewSourceType, Long reviewSourceId,
                                                String reviewSourceName) {
        if (actorId == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        AdminUserDO user = adminUserService.getUser(actorId);
        if (user == null || !authorizationService.isElectronicSignatureEnabled(actorId)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        return recordSignatureForSystemUser(actorId, user, 0L, password, comment, ACTION_TEAM_LEADER_REVIEW,
                null, null, null, null, null, null, null, reviewSourceType, reviewSourceId, reviewSourceName,
                null, null, null, null, null,
                null);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordTeamLeaderReviewSignature(Long actorId, String password, String comment,
                                                MesTeamLeaderReviewSignatureContext context) {
        if (context == null) {
            throw new IllegalArgumentException("Formal review signature context is required");
        }
        if (actorId == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        AdminUserDO user = adminUserService.getUser(actorId);
        if (user == null || !authorizationService.isElectronicSignatureEnabled(actorId)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        return recordSignatureForSystemUser(actorId, user, 0L, password, comment, ACTION_TEAM_LEADER_REVIEW,
                null, null, null, null, null, null, null,
                MesTeamLeaderReviewSignatureContext.SOURCE_TYPE, context.eventId(), context.sourceName(),
                context.reviewStatus(), null, context.revisionId(), null, context.payloadHash(), null);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordProductionSubmitSignature(Long actorId, String password, String comment,
                                                MesProductionSubmitSignatureContext context) {
        if (context == null) {
            throw exception(MesProductionSubmitSignatureContext.CONTEXT_INVALID);
        }
        if (actorId == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        return recordProductionSubmitSignature(actorId, AuthorizedSignatureIdentity.SYSTEM_USER, password, comment, context);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordProductionSubmitSignature(Long actorId, String identityDomain, String password, String comment,
                                                MesProductionSubmitSignatureContext context) {
        if (context == null || actorId == null) throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        if (AuthorizedSignatureIdentity.EMPLOYEE_PROFILE.equals(identityDomain)) {
            return recordProductionSubmitSignatureForEmployeeProfile(actorId, password, comment, context);
        }
        if (!AuthorizedSignatureIdentity.SYSTEM_USER.equals(identityDomain)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        AdminUserDO user = adminUserService.getUser(actorId);
        if (user == null) throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        if (!authorizationService.isElectronicSignatureEnabled(actorId)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        return recordSignatureForSystemUser(actorId, user, 0L, password, comment, ACTION_PRODUCTION_SUBMIT,
                null, null, null, null, null, null, null,
                MesProductionSubmitSignatureContext.SOURCE_TYPE, context.activeOrderId(), context.sourceName(),
                null, null, null, null, null,
                null);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordStage1SimulationSignature(Long actorId, String actionType, Long objectId,
                                                String simulationStage, String simulationRunId) {
        if (actorId == null || objectId == null || !isStage1SimulationAction(actionType)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        AdminUserDO user = adminUserService.getUser(actorId);
        if (user == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        LocalDateTime signedAt = nowAtDatabasePrecision();
        SignatureTimeEvidence signatureTimeEvidence =
                buildSignatureTimeEvidence(0L, actionType, actorId, signedAt, null);
        SignatureActorSnapshot actorSnapshot = buildActorSnapshot(user, actionType, null, null);
        String sourceName = "Stage1模拟";
        if (StrUtil.isNotBlank(simulationStage) || StrUtil.isNotBlank(simulationRunId)) {
            sourceName = sourceName + "[stage=" + StrUtil.blankToDefault(StrUtil.trim(simulationStage), "-")
                    + "][run=" + StrUtil.blankToDefault(StrUtil.trim(simulationRunId), "-") + "]";
        }
        MesProBatchRecordExecutionSignatureDO signature = MesProBatchRecordExecutionSignatureDO.builder()
                .executionId(0L)
                .actorId(actorId)
                .actionType(actionType)
                .signatureMode(SIGNATURE_MODE_SIMULATION_SESSION)
                .passwordVerified(Boolean.FALSE)
                .comment(sourceName)
                .signedAt(signedAt)
                .selectedSignedAt(signatureTimeEvidence.selectedSignedAt())
                .signatureDisplayAt(signatureTimeEvidence.signatureDisplayAt())
                .signatureTimeMode(signatureTimeEvidence.signatureTimeMode())
                .selectedTimeZone(signatureTimeEvidence.selectedTimeZone())
                .selectedTimeReason(signatureTimeEvidence.selectedTimeReason())
                .selectedTimePolicyVersion(signatureTimeEvidence.selectedTimePolicyVersion())
                .selectedTimeAuditHash(signatureTimeEvidence.selectedTimeAuditHash())
                .reviewSourceType("MES_ACTIVE_ORDER_SIMULATION")
                .reviewSourceId(objectId)
                .reviewSourceName(sourceName)
                .actorName(user.getNickname())
                .actorUsernameSnapshot(actorSnapshot.actorUsernameSnapshot())
                .actorNicknameSnapshot(actorSnapshot.actorNicknameSnapshot())
                .actorDeptIdSnapshot(actorSnapshot.actorDeptIdSnapshot())
                .actorDeptNameSnapshot(actorSnapshot.actorDeptNameSnapshot())
                .actorPostNamesSnapshot(actorSnapshot.actorPostNamesSnapshot())
                .actorRoleNamesSnapshot(actorSnapshot.actorRoleNamesSnapshot())
                .signaturePurpose(actorSnapshot.signaturePurpose())
                .authorizationBasis("Stage1模拟使用当前登录会话生成非正式模拟审计记录；未执行密码校验")
                .authenticationMethod(SIGNATURE_MODE_SIMULATION_SESSION)
                .recordVersionSnapshot(actorSnapshot.recordVersionSnapshot())
                .recordHashSnapshot(actorSnapshot.recordHashSnapshot())
                .clientIpSnapshot(actorSnapshot.clientIpSnapshot())
                .userAgentSnapshot(actorSnapshot.userAgentSnapshot())
                .snapshotStatus(actorSnapshot.snapshotStatus())
                .build();
        int inserted = signatureMapper.insert(signature);
        if (inserted <= 0 || signature.getId() == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        return signature.getId();
    }

    private boolean isStage1SimulationAction(String actionType) {
        return ACTION_PRODUCTION_SUBMIT.equals(actionType)
                || ACTION_PQC_SUBMIT.equals(actionType)
                || ACTION_TEAM_LEADER_REVIEW.equals(actionType);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordSubmitSignature(Long executionId, String password, String comment,
                                      MesProBatchRecordExecutionSignatureTimeCommand signatureTimeCommand) {
        return recordSignature(executionId, password, comment, ACTION_SUBMIT, signatureTimeCommand);
    }

    @Transactional(rollbackFor = Exception.class)
    public void attachSubmitSignatureProcessInstance(Long signatureId, Long executionId, String processInstanceId) {
        if (signatureId == null || executionId == null || StrUtil.isBlank(processInstanceId)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        MesProBatchRecordExecutionSignatureDO signature = signatureMapper.selectById(signatureId);
        if (signature == null || !executionId.equals(signature.getExecutionId())
                || !StrUtil.equals(ACTION_SUBMIT, signature.getActionType())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        int updated = signatureMapper.updateById(new MesProBatchRecordExecutionSignatureDO()
                .setId(signatureId)
                .setProcessInstanceId(processInstanceId));
        if (updated <= 0) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordApprovalSignature(MesProBatchRecordExecutionApprovalSignatureCommand command) {
        String actionType = resolveApprovalSignatureActionType(command.getApprovalResult());
        return recordSignature(command.getExecutionId(), command.getPassword(), command.getComment(), actionType,
                command.getProcessInstanceId(), command.getBpmTaskId(), command.getBpmTaskDefinitionKey(),
                command.getBpmTaskName(), command.getSignatureCellKey(), command.getSignatureRowIndex(),
                command.getSignatureColumnIndex(), command.getReviewSourceType(), command.getReviewSourceId(),
                command.getReviewSourceName(), command.getApprovalResult(), command.getReason(),
                command.getFieldAuditRevision(), command.getFieldAuditHeadHash(), command.getCellValuesHash(),
                command.getSignatureTimeCommand());
    }

    private String resolveApprovalSignatureActionType(String approvalResult) {
        if (ACTION_APPROVE.equals(approvalResult)) {
            return ACTION_APPROVE;
        }
        if (ACTION_REVIEW_APPROVE.equals(approvalResult)) {
            return ACTION_REVIEW_APPROVE;
        }
        if (ACTION_REJECT.equals(approvalResult)) {
            return ACTION_REJECT;
        }
        throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_CONTEXT_MISSING);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordArchiveSealSignature(Long executionId, String password, String comment) {
        return recordSignature(executionId, password, comment, ACTION_ARCHIVE_SEAL);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordArchiveSealSignature(Long executionId, String password, String comment,
                                           MesProBatchRecordExecutionSignatureTimeCommand signatureTimeCommand) {
        return recordSignature(executionId, password, comment, ACTION_ARCHIVE_SEAL, signatureTimeCommand);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordFormReviewSignature(Long executionId, String password, String comment,
                                          Long fieldAuditRevision, String fieldAuditHeadHash, String cellValuesHash) {
        return recordFormReviewSignature(executionId, password, comment, fieldAuditRevision, fieldAuditHeadHash,
                cellValuesHash, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long recordFormReviewSignature(Long executionId, String password, String comment,
                                          Long fieldAuditRevision, String fieldAuditHeadHash, String cellValuesHash,
                                          MesProBatchRecordExecutionSignatureTimeCommand signatureTimeCommand) {
        if (fieldAuditRevision == null || StrUtil.isBlank(fieldAuditHeadHash) || StrUtil.isBlank(cellValuesHash)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        return recordSignature(executionId, password, comment, ACTION_FORM_REVIEW,
                null, null, null, null, null, null, null, null, null, null, null, null,
                fieldAuditRevision, fieldAuditHeadHash, cellValuesHash, signatureTimeCommand);
    }

    @Transactional(rollbackFor = Exception.class)
    public void bindSignatureFieldAuditEvidence(Long signatureId, Long executionId, Long fieldAuditRevision,
                                                String fieldAuditHeadHash, String cellValuesHash) {
        if (signatureId == null || executionId == null || fieldAuditRevision == null
                || StrUtil.isBlank(fieldAuditHeadHash) || StrUtil.isBlank(cellValuesHash)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        MesProBatchRecordExecutionSignatureDO signature = signatureMapper.selectById(signatureId);
        if (signature == null || !executionId.equals(signature.getExecutionId())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        int updated = signatureMapper.updateById(new MesProBatchRecordExecutionSignatureDO()
                .setId(signatureId)
                .setFieldAuditRevision(fieldAuditRevision)
                .setFieldAuditHeadHash(fieldAuditHeadHash)
                .setCellValuesHash(cellValuesHash));
        if (updated <= 0) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
    }

    /** Patrol association changes retain evidence under the current operator's explicit confirmation. */
    @Transactional(rollbackFor = Exception.class)
    public MesProBatchRecordExecutionFieldAuditSignatureResult recordPqcPatrolRoundConfirmation(String reason, String challenge) {
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        if (actor == null || !authorizationService.isElectronicSignatureEnabled(actor)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        AdminUserDO user = adminUserService.getUser(actor);
        if (user == null || StrUtil.isBlank(user.getNickname()) || StrUtil.isBlank(reason)
                || challenge == null || !challenge.matches("[0-9a-f]{64}")) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, ACTION_PQC_PATROL_ROUND_CORRECTION,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, challenge);
        var result = electronicSignatureService.confirmSession(new ElectronicSignatureCommand(
                "MES", ACTION_PQC_PATROL_ROUND_CORRECTION, MesBatchRecordSignatureSubjectAdapter.SUBJECT_TYPE,
                subject, MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject), null, reason,
                "MES_CONFIRM|" + actor + "|" + ACTION_PQC_PATROL_ROUND_CORRECTION + "|" + DigestUtil.sha256Hex(subject), null, null));
        return new MesProBatchRecordExecutionFieldAuditSignatureResult().setSignatureId(result.signatureId())
                .setActorId(actor).setActorName(user.getNickname()).setSignatureMode("SESSION_CONFIRMATION")
                .setPasswordVerified(Boolean.FALSE).setSignedAt(result.signedAt()).setSignatureDisplayAt(result.signedAt());
    }

    /** The production correction service resolves and authorizes the original signer; callers cannot select one. */
    @Transactional(rollbackFor = Exception.class)
    public MesProBatchRecordExecutionFieldAuditSignatureResult recordProductionReturnCorrectionSignature(
            Long signerId, MesProBatchRecordExecutionFieldAuditSignatureCommand command) {
        Long operator = SecurityFrameworkUtils.getLoginUserId();
        AdminUserDO signer = signerId == null ? null : adminUserService.getUser(signerId);
        if (operator == null || signer == null || !authorizationService.isElectronicSignatureEnabled(signerId)
                || !"PRODUCTION_REPORT_CORRECTION".equals(command.getReasonCategory())
                || !Long.valueOf(0).equals(command.getExecutionId())
                || command.getSignatureChallengeHash() == null || !command.getSignatureChallengeHash().matches("[0-9a-f]{64}")) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        rejectUserSelectedSignatureTime(command.getSignatureTimeCommand());
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, ACTION_FIELD_CHANGE,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                command.getSignatureChallengeHash());
        var signed = electronicSignatureService.signAuthorized(new ElectronicSignatureCommand("MES", ACTION_FIELD_CHANGE,
                "MES_BATCH_RECORD", subject, MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject),
                command.getPassword(), command.getReasonText().trim(),
                "MES_PRODUCTION_RETURN|" + operator + "|" + signerId + "|" + command.getSignatureChallengeHash(), null, null),
                new AuthorizedSignatureIdentity(AuthorizedSignatureIdentity.SYSTEM_USER, signerId, signer.getNickname()), null);
        return new MesProBatchRecordExecutionFieldAuditSignatureResult().setSignatureId(signed.signatureId())
                .setActorId(signerId).setActorName(signer.getNickname()).setSignedAt(signed.signedAt())
                .setOperatorId(operator).setOperatorName(adminUserService.getUser(operator).getNickname())
                .setSignatureDisplayAt(signed.signedAt()).setSignatureMode(SIGNATURE_MODE_PASSWORD).setPasswordVerified(true);
    }

    @Transactional(rollbackFor = Exception.class)
    public MesProBatchRecordExecutionFieldAuditSignatureResult recordFieldChangeSignature(
            MesProBatchRecordExecutionFieldAuditSignatureCommand command) {
        Long actorId = SecurityFrameworkUtils.getLoginUserId();
        if (actorId == null || !authorizationService.isElectronicSignatureEnabled(actorId)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        AdminUserDO user = adminUserService.getUser(actorId);
        if (user == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID);
        }
        rejectUserSelectedSignatureTime(command.getSignatureTimeCommand());
        adminUserApi.reauthenticateForSignature(actorId, command.getPassword());
        LocalDateTime signedAt = nowAtDatabasePrecision();
        SignatureTimeEvidence signatureTimeEvidence =
                buildSignatureTimeEvidence(command.getExecutionId(), ACTION_FIELD_CHANGE, actorId, signedAt,
                        command.getSignatureTimeCommand());
        SignatureActorSnapshot actorSnapshot = buildActorSnapshot(user, ACTION_FIELD_CHANGE, null, null);
        MesProBatchRecordExecutionSignatureDO signature = MesProBatchRecordExecutionSignatureDO.builder()
                .executionId(command.getExecutionId())
                .actorId(actorId)
                .actionType(ACTION_FIELD_CHANGE)
                .signatureMode(SIGNATURE_MODE_PASSWORD)
                .passwordVerified(Boolean.TRUE)
                .comment(StrUtil.blankToDefault(StrUtil.trim(command.getReasonText()), null))
                .signedAt(signedAt)
                .selectedSignedAt(signatureTimeEvidence.selectedSignedAt())
                .signatureDisplayAt(signatureTimeEvidence.signatureDisplayAt())
                .signatureTimeMode(signatureTimeEvidence.signatureTimeMode())
                .selectedTimeZone(signatureTimeEvidence.selectedTimeZone())
                .selectedTimeReason(signatureTimeEvidence.selectedTimeReason())
                .selectedTimePolicyVersion(signatureTimeEvidence.selectedTimePolicyVersion())
                .selectedTimeAuditHash(signatureTimeEvidence.selectedTimeAuditHash())
                .reason(command.getReasonText())
                .actorName(user.getNickname())
                .actorUsernameSnapshot(actorSnapshot.actorUsernameSnapshot())
                .actorNicknameSnapshot(actorSnapshot.actorNicknameSnapshot())
                .actorDeptIdSnapshot(actorSnapshot.actorDeptIdSnapshot())
                .actorDeptNameSnapshot(actorSnapshot.actorDeptNameSnapshot())
                .actorPostNamesSnapshot(actorSnapshot.actorPostNamesSnapshot())
                .actorRoleNamesSnapshot(actorSnapshot.actorRoleNamesSnapshot())
                .signaturePurpose(actorSnapshot.signaturePurpose())
                .authorizationBasis(actorSnapshot.authorizationBasis())
                .authenticationMethod(actorSnapshot.authenticationMethod())
                .recordVersionSnapshot(actorSnapshot.recordVersionSnapshot())
                .recordHashSnapshot(actorSnapshot.recordHashSnapshot())
                .clientIpSnapshot(actorSnapshot.clientIpSnapshot())
                .userAgentSnapshot(actorSnapshot.userAgentSnapshot())
                .snapshotStatus(actorSnapshot.snapshotStatus())
                .reasonCategory(command.getReasonCategory())
                .signatureChallengeHash(command.getSignatureChallengeHash())
                .build();
        ElectronicSignatureResult unifiedSignature = signUnifiedSignature(actorId, command.getPassword(),
                command.getReasonText(), signature.getActionType(), signature.getExecutionId(),
                signature.getProcessInstanceId(), signature.getBpmTaskId(), signature.getBpmTaskDefinitionKey(),
                signature.getBpmTaskName(), signature.getSignatureCellKey(), signature.getSignatureRowIndex(),
                signature.getSignatureColumnIndex(), signature.getReviewSourceType(), signature.getReviewSourceId(),
                signature.getReviewSourceName(), signature.getApprovalResult(), signature.getReason(),
                signature.getFieldAuditRevision(), signature.getFieldAuditHeadHash(), signature.getCellValuesHash(),
                signature.getSignatureChallengeHash(), signatureTimeEvidence);
        return new MesProBatchRecordExecutionFieldAuditSignatureResult()
                .setSignatureId(unifiedSignature.signatureId())
                .setActorId(actorId)
                .setActorName(user.getNickname())
                .setSignatureMode(SIGNATURE_MODE_PASSWORD)
                .setPasswordVerified(Boolean.TRUE)
                .setSignedAt(unifiedSignature.signedAt())
                .setSelectedSignedAt(signatureTimeEvidence.selectedSignedAt())
                .setSignatureDisplayAt(unifiedSignature.signedAt())
                .setSignatureTimeMode(signatureTimeEvidence.signatureTimeMode())
                .setSelectedTimeZone(signatureTimeEvidence.selectedTimeZone())
                .setSelectedTimeReason(signatureTimeEvidence.selectedTimeReason())
                .setSelectedTimePolicyVersion(signatureTimeEvidence.selectedTimePolicyVersion())
                .setSelectedTimeAuditHash(signatureTimeEvidence.selectedTimeAuditHash());
    }

    @Transactional(rollbackFor = Exception.class)
    public MesProBatchRecordExecutionFieldAuditSignatureResult recordFieldChangeDraftSave(
            MesProBatchRecordExecutionFieldAuditSignatureCommand command) {
        if (command == null || command.getExecutionId() == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        Long actorId = SecurityFrameworkUtils.getLoginUserId();
        if (actorId == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        AdminUserDO user = adminUserService.getUser(actorId);
        if (user == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        gxpAuditService.acquireLedgerLock();
        LocalDateTime signedAt = nowAtDatabasePrecision();
        SignatureTimeEvidence signatureTimeEvidence =
                buildSignatureTimeEvidence(command.getExecutionId(), ACTION_FIELD_CHANGE, actorId, signedAt, null);
        SignatureActorSnapshot actorSnapshot = buildActorSnapshot(user, ACTION_FIELD_CHANGE, null, null);
        MesProBatchRecordExecutionSignatureDO signature = MesProBatchRecordExecutionSignatureDO.builder()
                .executionId(command.getExecutionId())
                .actorId(actorId)
                .actionType(ACTION_FIELD_CHANGE)
                .signatureMode(SIGNATURE_MODE_DRAFT_SESSION)
                .passwordVerified(Boolean.FALSE)
                .comment(StrUtil.blankToDefault(StrUtil.trim(command.getReasonText()), null))
                .signedAt(signedAt)
                .signatureDisplayAt(signatureTimeEvidence.signatureDisplayAt())
                .signatureTimeMode(signatureTimeEvidence.signatureTimeMode())
                .selectedTimeZone(signatureTimeEvidence.selectedTimeZone())
                .selectedTimeReason(signatureTimeEvidence.selectedTimeReason())
                .selectedTimePolicyVersion(signatureTimeEvidence.selectedTimePolicyVersion())
                .selectedTimeAuditHash(signatureTimeEvidence.selectedTimeAuditHash())
                .reason(command.getReasonText())
                .actorName(user.getNickname())
                .actorUsernameSnapshot(actorSnapshot.actorUsernameSnapshot())
                .actorNicknameSnapshot(actorSnapshot.actorNicknameSnapshot())
                .actorDeptIdSnapshot(actorSnapshot.actorDeptIdSnapshot())
                .actorDeptNameSnapshot(actorSnapshot.actorDeptNameSnapshot())
                .actorPostNamesSnapshot(actorSnapshot.actorPostNamesSnapshot())
                .actorRoleNamesSnapshot(actorSnapshot.actorRoleNamesSnapshot())
                .signaturePurpose(actorSnapshot.signaturePurpose())
                .authorizationBasis("登录会话保存；未执行电子签名")
                .authenticationMethod(SIGNATURE_MODE_DRAFT_SESSION)
                .recordVersionSnapshot(actorSnapshot.recordVersionSnapshot())
                .recordHashSnapshot(actorSnapshot.recordHashSnapshot())
                .clientIpSnapshot(actorSnapshot.clientIpSnapshot())
                .userAgentSnapshot(actorSnapshot.userAgentSnapshot())
                .snapshotStatus(actorSnapshot.snapshotStatus())
                .reasonCategory(command.getReasonCategory())
                .signatureChallengeHash(command.getSignatureChallengeHash())
                .build();
        int inserted = signatureMapper.insert(signature);
        if (inserted <= 0 || signature.getId() == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        appendProjectionAudit("edhr.field-save-evidence.create", "recordFieldChangeDraftSave", null,
                requirePersistedProjection(signature.getId()), false);
        return new MesProBatchRecordExecutionFieldAuditSignatureResult()
                .setSignatureId(signature.getId())
                .setActorId(actorId)
                .setActorName(user.getNickname())
                .setSignatureMode(SIGNATURE_MODE_DRAFT_SESSION)
                .setPasswordVerified(Boolean.FALSE)
                .setSignedAt(signedAt)
                .setSignatureDisplayAt(signatureTimeEvidence.signatureDisplayAt())
                .setSignatureTimeMode(signatureTimeEvidence.signatureTimeMode())
                .setSelectedTimeZone(signatureTimeEvidence.selectedTimeZone())
                .setSelectedTimeReason(signatureTimeEvidence.selectedTimeReason())
                .setSelectedTimePolicyVersion(signatureTimeEvidence.selectedTimePolicyVersion())
                .setSelectedTimeAuditHash(signatureTimeEvidence.selectedTimeAuditHash());
    }

    @Transactional(rollbackFor = Exception.class)
    public void attachFieldChangeSignature(MesProBatchRecordExecutionFieldAuditSignatureAttachCommand command) {
        if (command.getSignatureId() == null || command.getExecutionId() == null
                || command.getAuditBatchId() == null || StrUtil.isBlank(command.getSignatureChallengeHash())
                || command.getFieldAuditRevision() == null || StrUtil.isBlank(command.getFieldAuditHeadHash())
                || StrUtil.isBlank(command.getCellValuesHash())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        gxpAuditService.acquireLedgerLock();
        MesProBatchRecordExecutionSignatureDO signature = signatureMapper.selectOne(
                new LambdaQueryWrapper<MesProBatchRecordExecutionSignatureDO>()
                        .eq(MesProBatchRecordExecutionSignatureDO::getId, command.getSignatureId())
                        .last("FOR UPDATE"));
        if (signature == null || !command.getExecutionId().equals(signature.getExecutionId())
                || !StrUtil.equals(ACTION_FIELD_CHANGE, signature.getActionType())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        String beforeJson = JsonUtils.toJsonString(signature);
        int updated = signatureMapper.updateById(new MesProBatchRecordExecutionSignatureDO()
                .setId(command.getSignatureId())
                .setAuditBatchId(command.getAuditBatchId())
                .setSignatureChallengeHash(command.getSignatureChallengeHash())
                .setFieldAuditRevision(command.getFieldAuditRevision())
                .setFieldAuditHeadHash(command.getFieldAuditHeadHash())
                .setCellValuesHash(command.getCellValuesHash()));
        if (updated <= 0) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        appendProjectionAudit("edhr.field-save-evidence.bind", "attachFieldChangeSignature", beforeJson,
                requirePersistedProjection(command.getSignatureId()), false);
    }

    private Long recordSignature(Long executionId, String password, String comment, String actionType) {
        return recordSignature(executionId, password, comment, actionType, null);
    }

    private Long recordSignature(Long executionId, String password, String comment, String actionType,
                                 MesProBatchRecordExecutionSignatureTimeCommand signatureTimeCommand) {
        return recordSignature(executionId, password, comment, actionType,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                signatureTimeCommand);
    }

    private Long recordSignature(Long executionId, String password, String comment, String actionType,
                                 String processInstanceId, String bpmTaskId, String bpmTaskDefinitionKey,
                                 String bpmTaskName, String signatureCellKey, Integer signatureRowIndex,
                                 Integer signatureColumnIndex, String reviewSourceType, Long reviewSourceId,
                                 String reviewSourceName, String approvalResult, String reason,
                                 Long fieldAuditRevision, String fieldAuditHeadHash, String cellValuesHash) {
        return recordSignature(executionId, password, comment, actionType, processInstanceId, bpmTaskId,
                bpmTaskDefinitionKey, bpmTaskName, signatureCellKey, signatureRowIndex, signatureColumnIndex,
                reviewSourceType, reviewSourceId, reviewSourceName, approvalResult, reason, fieldAuditRevision,
                fieldAuditHeadHash, cellValuesHash, null);
    }

    private Long recordSignature(Long executionId, String password, String comment, String actionType,
                                 String processInstanceId, String bpmTaskId, String bpmTaskDefinitionKey,
                                 String bpmTaskName, String signatureCellKey, Integer signatureRowIndex,
                                 Integer signatureColumnIndex, String reviewSourceType, Long reviewSourceId,
                                 String reviewSourceName, String approvalResult, String reason,
                                 Long fieldAuditRevision, String fieldAuditHeadHash, String cellValuesHash,
                                 MesProBatchRecordExecutionSignatureTimeCommand signatureTimeCommand) {
        Long actorId = SecurityFrameworkUtils.getLoginUserId();
        return recordSignatureForActor(actorId, executionId, password, comment, actionType, processInstanceId,
                bpmTaskId, bpmTaskDefinitionKey, bpmTaskName, signatureCellKey, signatureRowIndex,
                signatureColumnIndex, reviewSourceType, reviewSourceId, reviewSourceName, approvalResult, reason,
                fieldAuditRevision, fieldAuditHeadHash, cellValuesHash, signatureTimeCommand);
    }

    private Long recordSignatureForActor(Long actorId, Long executionId, String password, String comment,
                                         String actionType, String processInstanceId, String bpmTaskId,
                                         String bpmTaskDefinitionKey, String bpmTaskName, String signatureCellKey,
                                         Integer signatureRowIndex, Integer signatureColumnIndex,
                                         String reviewSourceType, Long reviewSourceId, String reviewSourceName,
                                         String approvalResult, String reason, Long fieldAuditRevision,
                                         String fieldAuditHeadHash, String cellValuesHash,
                                         MesProBatchRecordExecutionSignatureTimeCommand signatureTimeCommand) {
        if (actorId == null || !authorizationService.isElectronicSignatureEnabled(actorId)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        AdminUserDO user = adminUserService.getUser(actorId);
        return recordSignatureForSystemUser(actorId, user, executionId, password, comment, actionType, processInstanceId,
                bpmTaskId, bpmTaskDefinitionKey, bpmTaskName, signatureCellKey, signatureRowIndex,
                signatureColumnIndex, reviewSourceType, reviewSourceId, reviewSourceName, approvalResult, reason,
                fieldAuditRevision, fieldAuditHeadHash, cellValuesHash, signatureTimeCommand);
    }

    private Long recordSignatureForSystemUser(Long actorId, AdminUserDO user, Long executionId, String password,
                                              String comment, String actionType, String processInstanceId,
                                              String bpmTaskId, String bpmTaskDefinitionKey, String bpmTaskName,
                                              String signatureCellKey, Integer signatureRowIndex,
                                              Integer signatureColumnIndex, String reviewSourceType,
                                              Long reviewSourceId, String reviewSourceName, String approvalResult,
                                              String reason, Long fieldAuditRevision, String fieldAuditHeadHash,
                                              String cellValuesHash,
                                              MesProBatchRecordExecutionSignatureTimeCommand signatureTimeCommand) {
        if (user == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID);
        }
        rejectUserSelectedSignatureTime(signatureTimeCommand);
        adminUserApi.reauthenticateForSignature(actorId, password);
        LocalDateTime signedAt = nowAtDatabasePrecision();
        SignatureTimeEvidence signatureTimeEvidence =
                buildSignatureTimeEvidence(executionId, actionType, actorId, signedAt, signatureTimeCommand);
        SignatureActorSnapshot actorSnapshot =
                buildActorSnapshot(user, actionType, fieldAuditRevision, cellValuesHash);
        MesProBatchRecordExecutionSignatureDO signature = MesProBatchRecordExecutionSignatureDO.builder()
                .executionId(executionId)
                .actorId(actorId)
                .actionType(actionType)
                .signatureMode(SIGNATURE_MODE_PASSWORD)
                .passwordVerified(Boolean.TRUE)
                .comment(StrUtil.blankToDefault(StrUtil.trim(comment), null))
                .signedAt(signedAt)
                .selectedSignedAt(signatureTimeEvidence.selectedSignedAt())
                .signatureDisplayAt(signatureTimeEvidence.signatureDisplayAt())
                .signatureTimeMode(signatureTimeEvidence.signatureTimeMode())
                .selectedTimeZone(signatureTimeEvidence.selectedTimeZone())
                .selectedTimeReason(signatureTimeEvidence.selectedTimeReason())
                .selectedTimePolicyVersion(signatureTimeEvidence.selectedTimePolicyVersion())
                .selectedTimeAuditHash(signatureTimeEvidence.selectedTimeAuditHash())
                .processInstanceId(processInstanceId)
                .bpmTaskId(bpmTaskId)
                .bpmTaskDefinitionKey(bpmTaskDefinitionKey)
                .bpmTaskName(bpmTaskName)
                .signatureCellKey(signatureCellKey)
                .signatureRowIndex(signatureRowIndex)
                .signatureColumnIndex(signatureColumnIndex)
                .reviewSourceType(reviewSourceType)
                .reviewSourceId(reviewSourceId)
                .reviewSourceName(reviewSourceName)
                .approvalResult(approvalResult)
                .reason(StrUtil.blankToDefault(StrUtil.trim(reason), null))
                .actorName(user.getNickname())
                .actorUsernameSnapshot(actorSnapshot.actorUsernameSnapshot())
                .actorNicknameSnapshot(actorSnapshot.actorNicknameSnapshot())
                .actorDeptIdSnapshot(actorSnapshot.actorDeptIdSnapshot())
                .actorDeptNameSnapshot(actorSnapshot.actorDeptNameSnapshot())
                .actorPostNamesSnapshot(actorSnapshot.actorPostNamesSnapshot())
                .actorRoleNamesSnapshot(actorSnapshot.actorRoleNamesSnapshot())
                .signaturePurpose(actorSnapshot.signaturePurpose())
                .authorizationBasis(actorSnapshot.authorizationBasis())
                .authenticationMethod(actorSnapshot.authenticationMethod())
                .recordVersionSnapshot(actorSnapshot.recordVersionSnapshot())
                .recordHashSnapshot(actorSnapshot.recordHashSnapshot())
                .clientIpSnapshot(actorSnapshot.clientIpSnapshot())
                .userAgentSnapshot(actorSnapshot.userAgentSnapshot())
                .snapshotStatus(actorSnapshot.snapshotStatus())
                .fieldAuditRevision(fieldAuditRevision)
                .fieldAuditHeadHash(fieldAuditHeadHash)
                .cellValuesHash(cellValuesHash)
                .build();
        return signUnifiedSignature(actorId, password, StrUtil.blankToDefault(StrUtil.trim(reason), comment), actionType,
                executionId, processInstanceId, bpmTaskId, bpmTaskDefinitionKey, bpmTaskName, signatureCellKey,
                signatureRowIndex, signatureColumnIndex, reviewSourceType, reviewSourceId, reviewSourceName,
                approvalResult, StrUtil.blankToDefault(StrUtil.trim(reason), comment), fieldAuditRevision,
                fieldAuditHeadHash, cellValuesHash, null, signatureTimeEvidence).signatureId();
    }

    private ElectronicSignatureResult signUnifiedSignature(Long actorId, String password, String comment,
                                                           String actionType, Long executionId,
                                                           String processInstanceId, String bpmTaskId,
                                                           String bpmTaskDefinitionKey, String bpmTaskName,
                                                           String signatureCellKey, Integer signatureRowIndex,
                                                           Integer signatureColumnIndex, String reviewSourceType,
                                                           Long reviewSourceId, String reviewSourceName,
                                                           String approvalResult, String reason,
                                                           Long fieldAuditRevision, String fieldAuditHeadHash,
                                                           String cellValuesHash, String signatureChallengeHash,
                                                           SignatureTimeEvidence signatureTimeEvidence) {
        String subjectId = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(executionId, actionType,
                processInstanceId, bpmTaskId, bpmTaskDefinitionKey, bpmTaskName, signatureCellKey,
                signatureRowIndex, signatureColumnIndex, reviewSourceType, reviewSourceId, reviewSourceName,
                approvalResult, fieldAuditRevision, fieldAuditHeadHash, cellValuesHash, signatureChallengeHash);
        boolean hasOpinionSource = ACTION_PQC_RELEASE.equals(actionType) || ACTION_APPROVE.equals(actionType);
        String userOpinion = StrUtil.blankToDefault(StrUtil.trim(reason), StrUtil.trim(comment));
        if (hasOpinionSource) {
            subjectId = MesBatchRecordSignatureSubjectAdapter.withOpinionSource(subjectId, userOpinion);
        }
        ElectronicSignatureCommand command = new ElectronicSignatureCommand(
                MesBatchRecordSignatureSubjectAdapter.MODULE_CODE,
                actionType,
                MesBatchRecordSignatureSubjectAdapter.SUBJECT_TYPE,
                subjectId,
                MesBatchRecordSignatureSubjectAdapter.subjectVersion(subjectId),
                password,
                StrUtil.blankToDefault(StrUtil.trim(reason), StrUtil.blankToDefault(StrUtil.trim(comment), actionType)),
                hasOpinionSource ? "MES_OPINION_V1|" + actorId + "|" + actionType + "|"
                        + DigestUtil.sha256Hex(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                            java.util.Arrays.asList(subjectId, userOpinion)))
                : (ACTION_PRODUCTION_SUBMIT.equals(actionType)
                        || (ACTION_PQC_SUBMIT.equals(actionType)
                            && MesPqcProcessSignatureContext.SOURCE_TYPE.equals(reviewSourceType))
                        || (ACTION_TEAM_LEADER_REVIEW.equals(actionType)
                            && MesTeamLeaderReviewSignatureContext.SOURCE_TYPE.equals(reviewSourceType)
                            && approvalResult != null && cellValuesHash != null))
                        ? "MES|" + actorId + "|" + actionType + "|" + DigestUtil.sha256Hex(subjectId)
                        : "MES|" + actorId + "|" + actionType + "|" + subjectId,
                businessOccurredAt(signatureTimeEvidence),
                businessTimeZone(signatureTimeEvidence));
        if (!Set.of(ACTION_PRODUCTION_SUBMIT, ACTION_PQC_SUBMIT, ACTION_TEAM_LEADER_REVIEW).contains(actionType)) {
            return electronicSignatureService.sign(command);
        }
        AdminUserDO signer = adminUserService.getUser(actorId);
        if (signer == null || StrUtil.isBlank(signer.getNickname())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        return electronicSignatureService.signAuthorized(command, new AuthorizedSignatureIdentity(AuthorizedSignatureIdentity.SYSTEM_USER, actorId,
                        signer.getNickname()), null);
    }

    private String businessOccurredAt(SignatureTimeEvidence signatureTimeEvidence) {
        return signatureTimeEvidence == null || signatureTimeEvidence.selectedSignedAt() == null
                ? null : signatureTimeEvidence.selectedSignedAt().toString();
    }

    private String businessTimeZone(SignatureTimeEvidence signatureTimeEvidence) {
        return signatureTimeEvidence == null || signatureTimeEvidence.selectedSignedAt() == null
                ? null : signatureTimeEvidence.selectedTimeZone();
    }

    private Long recordProductionSubmitSignatureForEmployeeProfile(Long actorId, String password, String comment,
                                                                   MesProductionSubmitSignatureContext context) {
        if (StrUtil.isBlank(password)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID);
        }
        MesProcessPoolTeamEmployeeProfileDO profile = employeeProfileMapper.selectById(actorId);
        if (profile == null
                || !Boolean.TRUE.equals(profile.getEnabled())
                || profile.getSystemUserId() != null
                || StrUtil.isBlank(SignatureCredentialPolicy.credentialHash(profile.getSignatureCredentialType(), profile.getSignaturePinHash(), profile.getSignaturePasswordHash()))) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        if (!((!SignatureCredentialPolicy.isPin(profile.getSignatureCredentialType()) || SignatureCredentialPolicy.validPin(password)) && passwordEncoder.matches(password, SignatureCredentialPolicy.credentialHash(profile.getSignatureCredentialType(), profile.getSignaturePinHash(), profile.getSignaturePasswordHash())))) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID);
        }
        String employeeCode = StrUtil.blankToDefault(StrUtil.trim(profile.getEmployeeCode()), null);
        String employeeName = StrUtil.blankToDefault(StrUtil.trim(profile.getEmployeeName()), null);
        String actorName = resolveEmployeeProfileDisplayName(profile);
        if (StrUtil.hasBlank(employeeCode, employeeName, actorName)) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        if (!Objects.equals(profile.getTenantId(), TenantContextHolder.getRequiredTenantId())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        String subjectId = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, ACTION_PRODUCTION_SUBMIT,
                null, null, null, null, null, null, null, MesProductionSubmitSignatureContext.SOURCE_TYPE,
                context.activeOrderId(), context.sourceName(), null, null, null, null, null);
        ElectronicSignatureCommand command = new ElectronicSignatureCommand(
                MesBatchRecordSignatureSubjectAdapter.MODULE_CODE, ACTION_PRODUCTION_SUBMIT,
                MesBatchRecordSignatureSubjectAdapter.SUBJECT_TYPE, subjectId,
                MesBatchRecordSignatureSubjectAdapter.subjectVersion(subjectId), password, comment,
                "MES|MES_EMPLOYEE_PROFILE|" + actorId + "|PRODUCTION_SUBMIT|" + DigestUtil.sha256Hex(subjectId),
                null, null);
        return electronicSignatureService.signAuthorized(command,
                new AuthorizedSignatureIdentity(AuthorizedSignatureIdentity.EMPLOYEE_PROFILE, actorId, actorName),
                () -> {
                    MesProcessPoolTeamEmployeeProfileDO current = employeeProfileMapper.selectById(actorId);
                    if (current == null || !Boolean.TRUE.equals(current.getEnabled()) || current.getSystemUserId() != null
                            || !Objects.equals(current.getTenantId(), TenantContextHolder.getRequiredTenantId())
                            || StrUtil.isBlank(SignatureCredentialPolicy.credentialHash(current.getSignatureCredentialType(), current.getSignaturePinHash(), current.getSignaturePasswordHash()))) {
                        throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
                    }
                    if (!((!SignatureCredentialPolicy.isPin(current.getSignatureCredentialType()) || SignatureCredentialPolicy.validPin(password)) && passwordEncoder.matches(password, SignatureCredentialPolicy.credentialHash(current.getSignatureCredentialType(), current.getSignaturePinHash(), current.getSignaturePasswordHash())))) {
                        throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID);
                    }
                }).signatureId();
    }

    private String resolveEmployeeProfileDisplayName(MesProcessPoolTeamEmployeeProfileDO profile) {
        String displayName = StrUtil.blankToDefault(StrUtil.trim(profile.getDisplayName()), null);
        if (displayName != null) {
            return displayName;
        }
        return StrUtil.blankToDefault(StrUtil.trim(profile.getEmployeeName()), null);
    }

    private MesProBatchRecordExecutionSignatureDO requirePersistedProjection(Long signatureId) {
        MesProBatchRecordExecutionSignatureDO persisted = signatureMapper.selectById(signatureId);
        if (persisted == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        return persisted;
    }

    private void appendProjectionAudit(String operationId, String sourceMethod, String beforeJson,
                                       MesProBatchRecordExecutionSignatureDO persisted, boolean employeeProfile) {
        String afterJson = JsonUtils.toJsonString(persisted);
        String afterHash = DigestUtil.sha256Hex(afterJson);
        String beforeHash = beforeJson == null ? null : DigestUtil.sha256Hex(beforeJson);
        List<GxpAuditRelation> relations = new ArrayList<>();
        relations.add(new GxpAuditRelation("SUBJECT", "MES_SIGNATURE_PROJECTION",
                String.valueOf(persisted.getId()), afterHash, afterHash));
        if (persisted.getExecutionId() != null && persisted.getExecutionId() > 0) {
            relations.add(new GxpAuditRelation("SOURCE", "BATCH_RECORD_EXECUTION",
                    String.valueOf(persisted.getExecutionId()), null, null));
        }
        if (employeeProfile) {
            relations.add(new GxpAuditRelation("PERFORMED_BY", "MES_EMPLOYEE_PROFILE",
                    String.valueOf(persisted.getActorId()), null, null));
        }
        String source = MesProBatchRecordExecutionSignatureService.class.getName() + "#" + sourceMethod;
        GxpAuditCommand command = GxpAuditCommand.builder()
                .operationId(operationId)
                .subjectId("MES_SIGNATURE_PROJECTION:" + persisted.getId())
                .subjectVersion(afterHash)
                .reason(beforeJson == null ? "Persist MES signature projection" : "Bind field-save evidence")
                .reasonSource("SYSTEM")
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state(beforeJson == null ? "ABSENT" : "PRESENT")
                        .objectVersion(beforeHash)
                        .canonicalJson(beforeJson == null ? "{}" : beforeJson).build())
                .afterState(GxpAuditStateEnvelope.builder().state("PRESENT")
                        .objectVersion(afterHash).canonicalJson(afterJson).build())
                .idempotencyKey("MES-SIG:" + DigestUtil.sha256Hex(JsonUtils.toJsonString(
                        List.of(operationId, persisted.getId(), beforeJson == null ? "ABSENT" : beforeJson, afterJson))))
                .requestId("MES-SIG:" + persisted.getId())
                .source(source).sourceLocator(source).sourceType("SERVICE_METHOD")
                .links(relations).build();
        // A MES employee-profile projection is not a system-user unified electronic signature.
        // Its signer is separate from the authenticated device account supplied by the audit kernel.
        if (employeeProfile) {
            command.setPerformedBy(JsonUtils.toJsonString(Map.of(
                    "identityDomain", "MES_EMPLOYEE_PROFILE", "id", persisted.getActorId(),
                    "tenantId", TenantContextHolder.getRequiredTenantId(),
                    "employeeCode", persisted.getActorUsernameSnapshot(),
                    "displayName", persisted.getActorName())));
        }
        gxpAuditService.append(command);
    }

    private SignatureActorSnapshot buildActorSnapshot(AdminUserDO user, String actionType,
                                                      Long fieldAuditRevision, String cellValuesHash) {
        if (user == null || user.getId() == null || StrUtil.isBlank(user.getUsername())
                || StrUtil.isBlank(user.getNickname())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
        Long actorId = user.getId();
        String postNames = resolvePostNames(user);
        String roleNames = resolveRoleNames(actorId);
        String deptName = resolveDeptName(user.getDeptId());
        boolean partialOrgSnapshot = StrUtil.hasBlank(postNames, roleNames);
        String recordVersion = fieldAuditRevision == null ? null : String.valueOf(fieldAuditRevision);
        String recordHash = StrUtil.blankToDefault(StrUtil.trim(cellValuesHash), null);
        return new SignatureActorSnapshot(
                user.getUsername(),
                user.getNickname(),
                user.getDeptId(),
                deptName,
                postNames,
                roleNames,
                resolveSignaturePurpose(actionType),
                partialOrgSnapshot ? AUTHORIZATION_BASIS_PARTIAL_ORG : AUTHORIZATION_BASIS_FULL,
                SIGNATURE_MODE_PASSWORD,
                recordVersion,
                recordHash,
                resolveClientIpSnapshot(),
                resolveUserAgentSnapshot(),
                partialOrgSnapshot ? SNAPSHOT_STATUS_CAPTURED_PARTIAL_ORG : SNAPSHOT_STATUS_CAPTURED);
    }

    private String resolveDeptName(Long deptId) {
        if (deptId == null) {
            return null;
        }
        DeptDO dept = deptService.getDept(deptId);
        return dept == null ? null : StrUtil.blankToDefault(StrUtil.trim(dept.getName()), null);
    }

    private String resolvePostNames(AdminUserDO user) {
        Set<Long> postIds = user.getPostIds();
        if (postIds == null || postIds.isEmpty()) {
            return null;
        }
        List<PostDO> posts = postService.getPostList(postIds);
        if (posts == null || posts.isEmpty()) {
            return null;
        }
        return posts.stream()
                .filter(post -> post != null && StrUtil.isNotBlank(post.getName()))
                .sorted(Comparator.comparing(PostDO::getName))
                .map(PostDO::getName)
                .collect(Collectors.joining("、"));
    }

    private String resolveRoleNames(Long actorId) {
        Set<Long> roleIds = permissionService.getUserRoleIdListByUserId(actorId);
        if (roleIds == null || roleIds.isEmpty()) {
            return null;
        }
        List<RoleDO> roles = roleService.getRoleList(roleIds);
        if (roles == null || roles.isEmpty()) {
            return null;
        }
        return roles.stream()
                .filter(role -> role != null && StrUtil.isNotBlank(role.getName()))
                .sorted(Comparator.comparing(RoleDO::getName))
                .map(RoleDO::getName)
                .collect(Collectors.joining("、"));
    }

    private String resolveSignaturePurpose(String actionType) {
        return switch (StrUtil.nullToEmpty(actionType)) {
            case ACTION_SUBMIT -> "提交审批";
            case ACTION_APPROVE -> "最终批准";
            case ACTION_REVIEW_APPROVE -> "审核签名";
            case ACTION_REJECT -> "审批驳回";
            case ACTION_ARCHIVE_SEAL -> "归档封存";
            case ACTION_FIELD_CHANGE -> "字段变更";
            case ACTION_FORM_REVIEW -> "表单复核";
            case ACTION_PRODUCTION_SUBMIT -> "一线生产报工提交";
            case ACTION_PQC_SUBMIT -> "PQC检验提交";
            case ACTION_PQC_RELEASE -> "PQC生产放行";
            case ACTION_MARKET_RELEASE -> "上市放行";
            case ACTION_TEAM_LEADER_REVIEW -> "组长复核";
            case ACTION_NONCONFORMANCE_REJECT -> "发起eDHR不合格评审";
            case ACTION_QA_DISPOSITION -> "QA不合格评审处置";
            case ACTION_NONCONFORMANCE_REVIEW_CREATE -> "创建eDHR不合格评审";
            case ACTION_DEVIATION_INITIATION -> "发起eDHR偏差";
            case ACTION_DEVIATION_HANDLING_PREPARE -> "偏差处理编制";
            case ACTION_DEVIATION_HANDLING_VERIFY -> "偏差处理验证";
            case ACTION_DEVIATION_HANDLING_DEPARTMENT -> "偏差部门负责人确认";
            case ACTION_DEVIATION_HANDLING_QA -> "偏差QA关闭确认";
            case ACTION_DEVIATION_HANDLING_QUALITY -> "偏差质量负责人批准";
            case ACTION_DEVIATION_HANDLING_MANAGEMENT -> "关键偏差管理者代表批准";
            default -> actionType;
        };
    }

    private String resolveClientIpSnapshot() {
        HttpServletRequest request = ServletUtils.getRequest();
        return request == null ? null : StrUtil.blankToDefault(ServletUtils.getClientIP(request), null);
    }

    private String resolveUserAgentSnapshot() {
        HttpServletRequest request = ServletUtils.getRequest();
        return request == null ? null : StrUtil.blankToDefault(ServletUtils.getUserAgent(request), null);
    }

    private SignatureTimeEvidence buildSignatureTimeEvidence(
            Long executionId,
            String actionType,
            Long actorId,
            LocalDateTime signedAt,
            MesProBatchRecordExecutionSignatureTimeCommand command) {
        String signatureTimeMode = SIGNATURE_TIME_MODE_SERVER;
        LocalDateTime displayAt = signedAt;
        String selectedTimeZone = DEFAULT_SIGNATURE_TIME_ZONE;
        String selectedTimeReason = "";
        rejectUserSelectedSignatureTime(command);
        String auditHash = DigestUtil.sha256Hex(String.join("|",
                SIGNATURE_TIME_POLICY_VERSION,
                value(executionId),
                value(actionType),
                value(actorId),
                value(signedAt),
                signatureTimeMode,
                value(displayAt),
                value(null),
                value(selectedTimeZone),
                value(selectedTimeReason)));
        return new SignatureTimeEvidence(
                null,
                displayAt,
                signatureTimeMode,
                selectedTimeZone,
                selectedTimeReason,
                SIGNATURE_TIME_POLICY_VERSION,
                auditHash);
    }

    private void rejectUserSelectedSignatureTime(MesProBatchRecordExecutionSignatureTimeCommand command) {
        if (command == null) {
            return;
        }
        if (command.getSelectedSignedAt() != null
                || StrUtil.isNotBlank(command.getSelectedTimeZone())
                || StrUtil.isNotBlank(command.getSelectedTimeReason())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED);
        }
    }

    private String value(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private LocalDateTime nowAtDatabasePrecision() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    private record SignatureTimeEvidence(LocalDateTime selectedSignedAt,
                                          LocalDateTime signatureDisplayAt,
                                          String signatureTimeMode,
                                         String selectedTimeZone,
                                         String selectedTimeReason,
                                         String selectedTimePolicyVersion,
                                          String selectedTimeAuditHash) {
    }

    private record SignatureActorSnapshot(String actorUsernameSnapshot,
                                          String actorNicknameSnapshot,
                                          Long actorDeptIdSnapshot,
                                          String actorDeptNameSnapshot,
                                          String actorPostNamesSnapshot,
                                          String actorRoleNamesSnapshot,
                                          String signaturePurpose,
                                          String authorizationBasis,
                                          String authenticationMethod,
                                          String recordVersionSnapshot,
                                          String recordHashSnapshot,
                                          String clientIpSnapshot,
                                          String userAgentSnapshot,
                                          String snapshotStatus) {
    }
}
