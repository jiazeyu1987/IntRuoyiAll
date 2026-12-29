package cn.iocoder.yudao.module.dcc.service.file;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalReviewReason;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.PostDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.dept.PostService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.Objects;
import cn.iocoder.yudao.module.system.service.signature.SignatureCredentialPolicy;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_REASON_REQUIRED;

@Service
@Validated
public class DccSignatureVerificationServiceImpl implements DccSignatureVerificationService {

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
    private DccElectronicSignatureAuthorizationService electronicSignatureAuthorizationService;
    @Resource
    private DccControlledFileSignatureEvidenceService signatureEvidenceService;
    @Resource
    private DccElectronicSignatureImageService signatureImageService;
    @Resource
    private ElectronicSignatureService electronicSignatureService;
    @Resource private cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService signatureQueryService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DccUnifiedSignatureResult verifyPasswordAndCreateSignature(Long actorId, Long controlledFileId, String taskId,
                                                                      String stageCode, String actionType,
                                                                      String password, String comment) {
        return createSignature(actorId, controlledFileId, taskId, null, stageCode, actionType, password, comment);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DccUnifiedSignatureResult signWorkflowRouting(Long actorId, Long controlledFileId, String taskId,
            String processInstanceId, String stageCode, String password, String comment, DccWorkflowRoutingFacts routing) {
        if (StrUtil.isBlank(processInstanceId) || routing == null) {
            throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        }
        return createSignature(actorId, controlledFileId, taskId, processInstanceId, stageCode, routing.actionType(),
                password, comment, null, null, null, routing);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DccUnifiedSignatureResult signAssignment(Long actorId, Long controlledFileId, String taskId,
            String processInstanceId, String password, String comment, DccSignoffAssignmentFacts facts) {
        if (StrUtil.isBlank(processInstanceId) || facts == null || facts.assignees().isEmpty()
                || StrUtil.hasBlank(facts.assignmentPayloadHash(), facts.relationPayloadHash())) {
            throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        }
        return createSignature(actorId, controlledFileId, taskId, processInstanceId, "MATRIX_REVIEW",
                "ASSIGN", password, comment, null, null, facts, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DccUnifiedSignatureResult verifyPasswordAndCreateWorkflowSignature(Long actorId, Long controlledFileId,
            String taskId, String processInstanceId, String stageCode, String actionType, String password, String comment) {
        if (StrUtil.isBlank(processInstanceId)) throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        return createSignature(actorId, controlledFileId, taskId, processInstanceId, stageCode, actionType, password, comment);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DccUnifiedSignatureResult verifyPasswordAndCreateDelayedConfirmationSignature(Long actorId, Long controlledFileId,
            String taskId, String processInstanceId, Integer attributeRound, LocalDateTime selectedEffectiveTime, String password, String comment) {
        if(StrUtil.isBlank(processInstanceId) || attributeRound==null || attributeRound<=0 || selectedEffectiveTime==null || selectedEffectiveTime.getNano()!=0)
            throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        return createSignature(actorId, controlledFileId, taskId, processInstanceId, "DELAYED_EFFECTIVE_CONFIRM",
                "APPROVE", password, comment, selectedEffectiveTime, attributeRound, null, null);
    }

    private DccUnifiedSignatureResult createSignature(Long actorId, Long controlledFileId, String taskId,
            String processInstanceId, String stageCode, String actionType, String password, String comment) {
        return createSignature(actorId, controlledFileId, taskId, processInstanceId, stageCode, actionType,
                password, comment, null, null, null, null);
    }
    private DccUnifiedSignatureResult createSignature(Long actorId, Long controlledFileId, String taskId,
            String processInstanceId, String stageCode, String actionType, String password, String comment,
            LocalDateTime selectedEffectiveTime, Integer attributeRound, DccSignoffAssignmentFacts assignment,
            DccWorkflowRoutingFacts routing) {
        if ("ASSIGN".equals(actionType) != (assignment != null)) {
            throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        }
        String reasonText = "APPROVE".equals(actionType)
                || "DISTRIBUTION".equals(stageCode) && "DISTRIBUTION_ACK".equals(actionType)
                ? ApprovalReviewReason.normalize(comment) : requireReasonText(ApprovalReviewReason.normalize(comment));
        electronicSignatureAuthorizationService.validateElectronicSignatureEnabled(actorId);
        String meaningCode = resolveMeaningCode(stageCode, actionType);
        AdminUserDO user = adminUserService.getUser(actorId);
        boolean delayed="DELAYED_EFFECTIVE_CONFIRM".equals(stageCode);
        SignatureActorSnapshot actorSnapshot = buildActorSnapshot(user, meaningCode);
        DccElectronicSignatureImageSnapshot imageSnapshot = signatureImageService.requireSigningSnapshot(actorId);
        DccControlledFileSignatureEvidenceCreateReq evidenceRequest = DccControlledFileSignatureEvidenceCreateReq.builder()
                        .tenantId(TenantContextHolder.getRequiredTenantId())
                        .controlledFileId(controlledFileId)
                        .taskId(taskId)
                        .processInstanceId(processInstanceId)
                        .taskActionResult(normalizeTaskActionResult(actionType))
                        .meaningCode(meaningCode)
                        .signerUserId(actorId)
                        .signerDeptId(user.getDeptId())
                        .signerUsername(actorSnapshot.actorUsernameSnapshot())
                        .signerNickname(actorSnapshot.actorNicknameSnapshot())
                        .signerDeptName(actorSnapshot.actorDeptNameSnapshot())
                        .signerPostNames(actorSnapshot.actorPostNamesSnapshot())
                        .signerRoleNames(actorSnapshot.actorRoleNamesSnapshot())
                        .signaturePurpose(actorSnapshot.signaturePurpose())
                        .authorizationBasis(actorSnapshot.authorizationBasis())
                        .authenticationMethod(actorSnapshot.authenticationMethod())
                        .selectedEffectiveTime(selectedEffectiveTime).attributeRound(attributeRound)
                        .reasonText(reasonText).assignment(assignment).routing(routing)
                        .controlledCopyHashStatus(DccControlledFileSignatureEvidenceServiceImpl.COPY_HASH_STATUS_NOT_APPLICABLE)
                        .signatureImageId(imageSnapshot.getImageId())
                        .signatureImageVersionNo(imageSnapshot.getVersionNo())
                        .signatureImageFileId(imageSnapshot.getFileId())
                        .signatureImageFileUrl(imageSnapshot.getFileUrl())
                        .signatureImageSha256(imageSnapshot.getSha256())
                        .signatureImageContentType(imageSnapshot.getContentType())
                        .signatureImageFileSize(imageSnapshot.getFileSize())
                        .signatureImageStatusSnapshot(imageSnapshot.getImageStatus())
                        .signatureImageVerifiedStatus(imageSnapshot.getVerifiedStatus())
                        .build();
        var evidence = signatureEvidenceService.prepareSigningIntent(evidenceRequest);
        String subjectId = DccControlledFileSignatureSubjectAdapter.encodeSubjectId(controlledFileId, taskId,
                stageCode, actionType, meaningCode, evidence);
        ElectronicSignatureCommand unifiedCommand = new ElectronicSignatureCommand(
                DccControlledFileSignatureSubjectAdapter.MODULE_CODE,
                actionType,
                DccControlledFileSignatureSubjectAdapter.SUBJECT_TYPE,
                subjectId,
                DccControlledFileSignatureSubjectAdapter.subjectVersion(subjectId),
                password,
                reasonText,
                idempotencyKey(actorId, controlledFileId, taskId, stageCode, actionType, meaningCode, evidence),
                null,
                null);
        ElectronicSignatureResult signature;
        try (var scope = DccControlledFileSignatureSubjectAdapter.openIntent(evidence,
                actorSnapshot.clientIpSnapshot(), actorSnapshot.userAgentSnapshot(), resolveMeaningLabel(meaningCode))) {
            signature = electronicSignatureService.sign(unifiedCommand);
        }
        if(signature==null || signature.signatureId()==null || signature.signatureId()<=0
                || !"VALID".equals(signature.verificationStatus()) || signature.signedAt()==null
                || StrUtil.hasBlank(signature.subjectVersion(),signature.contentHash(),signature.evidenceHash(),
                    signature.algorithm(),signature.keyVersion(),signature.timeEvidenceId()))
            throw exception(CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED);
        LocalDateTime signedAt = signature.signedAt();
        if (delayed && selectedEffectiveTime.isBefore(signedAt)) {
            throw new IllegalArgumentException("生效时间早于本次真实签名时间，请重新选择");
        }
        var persisted = signatureQueryService.getById(signature.signatureId());
        if (persisted == null || !Objects.equals(persisted.actorId(), actorId)
                || !Objects.equals(persisted.signedAt(), signedAt)
                || !Objects.equals(persisted.subjectId(), subjectId)
                || !Objects.equals(persisted.processInstanceId(), processInstanceId)
                || !Objects.equals(persisted.taskId(), taskId)
                || !Objects.equals(persisted.authenticationMethod(), "SESSION_PLUS_" + actorSnapshot.authenticationMethod())) {
            throw exception(CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED);
        }
        var content = JsonUtils.parseTree(persisted.canonicalContentJson());
        if (!signedAt.toString().equals(content.path("serverSignedAt").asText())
                || !content.hasNonNull("derivedSignatureEvidence")
                || (assignment != null && !assignment.equals(JsonUtils.parseObject(
                        content.path("assignment").toString(), DccSignoffAssignmentFacts.class)))
                || (routing != null && !routing.equals(JsonUtils.parseObject(
                        content.path("routing").toString(), DccWorkflowRoutingFacts.class)))
                || !imageSnapshot.getSha256().equals(content.path("signatureImage").path("snapshot").path("sha256").asText())
                || !String.valueOf(imageSnapshot.getImageId()).equals(content.path("signatureImage").path("snapshot").path("imageId").asText())) {
            throw exception(CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED);
        }
        evidence = JsonUtils.parseObject(content.get("derivedSignatureEvidence").toString(), DccControlledFileSignatureEvidence.class);
        if (evidence == null || !Objects.equals(evidence.getSelectedEffectiveTime(), selectedEffectiveTime)
                || !Objects.equals(evidence.getAttributeRound(), attributeRound)
                || !"VALID".equals(evidence.getEvidenceStatus())
                || delayed && !DccControlledFileSignatureEvidenceServiceImpl.PAYLOAD_VERSION_V5_DELAYED.equals(evidence.getEvidencePayloadVersion())) {
            throw exception(CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED);
        }
        return DccUnifiedSignatureResult.builder()
                .signatureId(signature.signatureId())
                .controlledFileId(controlledFileId)
                .revisionId(evidence.getRevisionId())
                .versionNo(evidence.getVersionNo())
                .meaningCode(meaningCode)
                .controlledCopyHashStatus(evidence.getControlledCopyHashStatus())
                .evidenceStatus(evidence.getEvidenceStatus())
                .evidenceHash(evidence.getEvidenceHash())
                .signedAt(signedAt)
                .businessOccurredAt(persisted.businessOccurredAt())
                .build();
    }

    private static String requireReasonText(String comment) {
        if (StrUtil.isBlank(comment)) {
            throw exception(CONTROLLED_FILE_SIGNATURE_REASON_REQUIRED);
        }
        return StrUtil.trim(comment);
    }

    private static String resolveMeaningLabel(String meaningCode) {
        return switch (StrUtil.trimToEmpty(meaningCode)) {
            case "DELAYED_EFFECTIVE_CONFIRM_APPROVE" -> "延迟生效确认";
            case "MATRIX_REVIEW_ASSIGN" -> "会签指派确认";
            case "APPROVE", "SUPERVISOR_REVIEW_APPROVE", "APPLICANT_REWORK_APPROVE", "DOC_CONTROL_REVIEW_APPROVE", "MATRIX_REVIEW_APPROVE",
                    "MATRIX_APPROVAL_APPROVE", "DOC_CONTROL_APPROVAL_APPROVE" -> "审批通过";
            case "REJECT", "SUPERVISOR_REVIEW_REJECT", "APPLICANT_REWORK_REJECT", "DOC_CONTROL_REVIEW_REJECT", "MATRIX_REVIEW_REJECT",
                    "MATRIX_APPROVAL_REJECT", "DOC_CONTROL_APPROVAL_REJECT" -> "审批驳回";
            case "RETURN", "APPLICANT_REWORK_RETURN", "DOC_CONTROL_REVIEW_RETURN", "MATRIX_REVIEW_RETURN",
                    "MATRIX_APPROVAL_RETURN", "DOC_CONTROL_APPROVAL_RETURN" -> "流程回退";
            case "TRANSFER", "SUPERVISOR_REVIEW_TRANSFER", "APPLICANT_REWORK_TRANSFER", "DOC_CONTROL_REVIEW_TRANSFER", "MATRIX_REVIEW_TRANSFER",
                    "MATRIX_APPROVAL_TRANSFER", "DOC_CONTROL_APPROVAL_TRANSFER" -> "任务转办";
            case "ADD_SIGN", "APPLICANT_REWORK_ADD_SIGN", "DOC_CONTROL_REVIEW_ADD_SIGN", "MATRIX_REVIEW_ADD_SIGN",
                    "MATRIX_APPROVAL_ADD_SIGN", "DOC_CONTROL_APPROVAL_ADD_SIGN" -> "加签";
            case "DISTRIBUTION_ACK" -> "分发确认";
            case "DISTRIBUTION_SIGN" -> "分发签收";
            default -> meaningCode;
        };
    }

    private static String idempotencyKey(Long actorId, Long controlledFileId, String taskId, String stageCode,
                                         String actionType, String meaningCode,
                                         DccControlledFileSignatureEvidence evidence) {
        return "DCC|" + actorId
                + "|" + controlledFileId
                + "|" + taskId
                + "|" + stageCode
                + "|" + actionType
                + "|" + meaningCode
                + "|" + evidence.getRevisionId()
                + "|" + evidence.getVersionNo()
                + "|" + ApprovalSignatureHash.sha256(evidence.getCanonicalPayload());
    }

    private SignatureActorSnapshot buildActorSnapshot(AdminUserDO user, String meaningCode) {
        if (user == null || user.getId() == null || StrUtil.isBlank(user.getUsername())
                || StrUtil.isBlank(user.getNickname())) {
            throw exception(CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED);
        }
        // 岗位仅保留签名时的真实配置，不作为组织关系和矩阵审批资格的前提。
        String postNames = resolvePostNames(user);
        String roleNames = resolveRoleNames(user.getId());
        return new SignatureActorSnapshot(
                user.getUsername(),
                user.getNickname(),
                user.getDeptId(),
                resolveDeptName(user.getDeptId()),
                postNames,
                roleNames,
                meaningCode,
                "DCC电子签名授权启用；系统角色/岗位快照已记录",
                SignatureCredentialPolicy.requireType(user.getSignatureCredentialType()),
                resolveClientIpSnapshot(),
                resolveUserAgentSnapshot(),
                "CAPTURED");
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

    private String resolveClientIpSnapshot() {
        HttpServletRequest request = ServletUtils.getRequest();
        return request == null ? null : StrUtil.blankToDefault(ServletUtils.getClientIP(request), null);
    }

    private String resolveUserAgentSnapshot() {
        HttpServletRequest request = ServletUtils.getRequest();
        return request == null ? null : StrUtil.blankToDefault(ServletUtils.getUserAgent(request), null);
    }

    private static String normalizeTaskActionResult(String actionType) {
        if (actionType == null) {
            throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        }
        return switch (actionType) {
            case "APPROVE" -> "APPROVED";
            case "REJECT" -> "REJECTED";
            case "RETURN" -> "RETURNED";
            case "TRANSFER" -> "TRANSFERRED";
            case "ADD_SIGN" -> "SIGN_ADDED";
            case "ASSIGN" -> "ASSIGNED";
            case "DISTRIBUTION_ACK" -> "DISTRIBUTION_ACK";
            case "DISTRIBUTION_SIGN" -> "DISTRIBUTION_SIGN";
            default -> throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        };
    }

    private static String resolveMeaningCode(String stageCode, String actionType) {
        if (stageCode == null) {
            throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        }
        String stagePrefix = switch (stageCode) {
            case "SUPERVISOR_REVIEW" -> "SUPERVISOR_REVIEW";
            case "DELAYED_EFFECTIVE_CONFIRM" -> "DELAYED_EFFECTIVE_CONFIRM";
            case "APPLICANT_REWORK" -> "APPLICANT_REWORK";
            case "DOC_CONTROL_REVIEW" -> "DOC_CONTROL_REVIEW";
            case "MATRIX_REVIEW" -> "MATRIX_REVIEW";
            case "MATRIX_APPROVAL" -> "MATRIX_APPROVAL";
            case "DOC_CONTROL_APPROVAL" -> "DOC_CONTROL_APPROVAL";
            case "DISTRIBUTION" -> "DISTRIBUTION";
            default -> throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        };
        if ("DISTRIBUTION".equals(stagePrefix)) {
            return switch (actionType) {
                case "DISTRIBUTION_ACK" -> "DISTRIBUTION_ACK";
                case "DISTRIBUTION_SIGN" -> "DISTRIBUTION_SIGN";
                default -> throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
            };
        }
        return stagePrefix + "_" + resolveMeaningSuffix(actionType);
    }

    private static String resolveMeaningSuffix(String actionType) {
        if (actionType == null) {
            throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        }
        return switch (actionType) {
            case "APPROVE" -> "APPROVE";
            case "REJECT" -> "REJECT";
            case "RETURN" -> "RETURN";
            case "TRANSFER" -> "TRANSFER";
            case "ADD_SIGN" -> "ADD_SIGN";
            case "ASSIGN" -> "ASSIGN";
            default -> throw exception(CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        };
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
                                          String clientIpSnapshot,
                                          String userAgentSnapshot,
                                          String snapshotStatus) {
    }
}
