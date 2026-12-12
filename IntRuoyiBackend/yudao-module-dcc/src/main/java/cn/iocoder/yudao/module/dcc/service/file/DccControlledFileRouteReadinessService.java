package cn.iocoder.yudao.module.dcc.service.file;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRoutePreviewRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRouteReadinessBlockerRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRouteReadinessRespVO;
import cn.iocoder.yudao.module.dcc.enums.DccControlledFileChangeTypeEnum;
import cn.iocoder.yudao.module.dcc.enums.DccControlledFileStageCodeEnum;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.APPROVAL_POSITION_UPLOADER_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.APPROVAL_POSITION_UPLOADER_MAPPING_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ROUTE_NOT_CONFIGURED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ROUTE_NOT_READY;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.ROUTE_PREVIEW_APPROVER_NOT_FOUND;

@Service
public class DccControlledFileRouteReadinessService {

    static final String BLOCKER_ACCOUNT = "APPROVER_ACCOUNT_INVALID";
    static final String BLOCKER_PERMISSION = "APPROVER_STAGE_PERMISSION_MISSING";
    static final String BLOCKER_AUTHORIZATION = "APPROVER_SIGNATURE_NOT_AUTHORIZED";
    static final String BLOCKER_IMAGE = "APPROVER_SIGNATURE_IMAGE_INVALID";
    static final String BLOCKER_ORGANIZATION = "SUBMITTER_ORG_MAPPING_INVALID";

    private static final String REVIEW_PERMISSION = "dcc:controlled-file:review";
    private static final String APPROVE_PERMISSION = "dcc:controlled-file:approve";

    @Resource
    private DccControlledFileApprovalRouteAssigneeResolver routeAssigneeResolver;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PermissionApi permissionApi;
    @Resource
    private DccElectronicSignatureAuthorizationService signatureAuthorizationService;
    @Resource
    private DccElectronicSignatureImageService signatureImageService;

    public RouteReadinessEvaluation evaluate(Long categoryId, Long submitterUserId, List<Long> selectedSignoffUserIds) {
        return evaluate(categoryId, submitterUserId, selectedSignoffUserIds, null);
    }

    public RouteReadinessEvaluation evaluate(Long categoryId, Long submitterUserId, List<Long> selectedSignoffUserIds,
                                             String actionType) {
        rejectManualSignoffUsersForActionRoute(actionType, selectedSignoffUserIds);
        DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute resolvedRoute;
        try {
            resolvedRoute = routeAssigneeResolver.resolveRouteForReadiness(categoryId, submitterUserId, actionType);
        } catch (ServiceException ex) {
            if (ex.getCode() != APPROVAL_POSITION_UPLOADER_CONTEXT_REQUIRED.getCode()
                    && ex.getCode() != APPROVAL_POSITION_UPLOADER_MAPPING_INVALID.getCode()) {
                throw ex;
            }
            DccControlledFileRouteReadinessBlockerRespVO blocker =
                    DccControlledFileRouteReadinessBlockerRespVO.builder()
                            .reasonCode(BLOCKER_ORGANIZATION)
                            .message("提交人部门或部门负责人配置不完整：" + ex.getMessage())
                            .userId(submitterUserId)
                            .build();
            return new RouteReadinessEvaluation(null, DccControlledFileRouteReadinessRespVO.builder()
                    .ready(false)
                    .nodes(List.of())
                    .blockers(List.of(blocker))
                    .build());
        }
        resolvedRoute = applySelectedSignoffUsers(resolvedRoute, selectedSignoffUserIds);
        return evaluateResolvedRoute(resolvedRoute);
    }

    private void rejectManualSignoffUsersForActionRoute(String actionType, List<Long> selectedSignoffUserIds) {
        if (DccControlledFileChangeTypeEnum.isValid(actionType)
                && selectedSignoffUserIds != null && !selectedSignoffUserIds.isEmpty()) {
            throw exception(CONTROLLED_FILE_ROUTE_NOT_READY, "会签人由部门矩阵负责人配置，预检请求不得手选会签人");
        }
    }

    private RouteReadinessEvaluation evaluateResolvedRoute(
            DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute resolvedRoute) {
        // Formal matrix participants receive authority from the frozen route and their exact task.
        return evaluateResolvedRoute(resolvedRoute, resolvedRoute.sourceApprovalMatrix() == null
                && resolvedRoute.applicationCustomSource() == null);
    }

    private RouteReadinessEvaluation evaluateResolvedRoute(
            DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute resolvedRoute, boolean requireStagePermission) {
        LinkedHashSet<Long> userIds = resolvedRoute.nodes().stream()
                .flatMap(node -> node.resolvedUserIds().stream())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<Long> orderedUserIds = new ArrayList<>(userIds);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserList(orderedUserIds).stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(AdminUserRespDTO::getId, user -> user,
                        (left, right) -> { throw new IllegalStateException("审批账号目录存在重复身份"); }, LinkedHashMap::new));
        Map<Long, Boolean> authorizationMap = signatureAuthorizationService.getAuthorizationMap(orderedUserIds);
        Map<Long, Boolean> imageValidityMap = resolveImageValidity(orderedUserIds);
        List<DccControlledFileRouteReadinessBlockerRespVO> blockers = new ArrayList<>();
        for (DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode node : resolvedRoute.nodes()) {
            String requiredPermission = requiredPermission(node.stageCode());
            for (Long userId : node.resolvedUserIds()) {
                AdminUserRespDTO user = userMap.get(userId);
                String userName = userName(userId, user);
                if (user == null || !Objects.equals(user.getTenantId(),TenantContextHolder.getRequiredTenantId())
                        || !Integer.valueOf(0).equals(user.getStatus())) {
                    blockers.add(blocker(BLOCKER_ACCOUNT, "审批人不存在、已停用或不属于本租户", node, userId, userName));
                }
                if (requireStagePermission && !permissionApi.hasAnyPermissions(userId, requiredPermission)) {
                    blockers.add(blocker(BLOCKER_PERMISSION, "审批人缺少当前阶段文控权限", node, userId, userName));
                }
                if (!Boolean.TRUE.equals(authorizationMap.get(userId))) {
                    blockers.add(blocker(BLOCKER_AUTHORIZATION, "审批人未获电子签名授权", node, userId, userName));
                }
                if (!Boolean.TRUE.equals(imageValidityMap.get(userId))) {
                    blockers.add(blocker(BLOCKER_IMAGE, "审批人未配置有效签名图片", node, userId, userName));
                }
            }
        }
        return new RouteReadinessEvaluation(resolvedRoute, DccControlledFileRouteReadinessRespVO.builder()
                .ready(blockers.isEmpty())
                .nodes(resolvedRoute.nodes().stream().map(this::toPreviewNode).toList())
                .blockers(blockers)
                .build());
    }

    /** External review explicitly selects people; native workflows retain department obligations. */
    public RouteReadinessEvaluation evaluateExternal(Long categoryId, Long actorId, List<Long> participants) {
        if (participants == null || participants.isEmpty() || participants.stream().anyMatch(Objects::isNull)
                || new LinkedHashSet<>(participants).size() != participants.size() || participants.contains(actorId))
            throw exception(ROUTE_PREVIEW_APPROVER_NOT_FOUND);
        adminUserApi.validateUserList(participants);
        var route = routeAssigneeResolver.resolveRouteForReadiness(categoryId, actorId, null);
        var nodes = route.nodes().stream().map(node -> {
            if (!"MATRIX_REVIEW".equals(node.stageCode())) return node;
            return new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode(node.stageNo(), node.stageCode(),
                    node.stageName(), node.stageOrder(), "USER", participants.get(0), List.copyOf(participants),
                    node.approveMethod(), node.approveRatio(), node.requireAllApprovals(), List.copyOf(participants));
        }).toList();
        if (nodes.stream().noneMatch(node -> "MATRIX_REVIEW".equals(node.stageCode())))
            throw exception(CONTROLLED_FILE_ROUTE_NOT_CONFIGURED);
        return evaluateResolvedRoute(new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute(route.route(), nodes));
    }
    public RouteReadinessEvaluation evaluateDepartments(Long categoryId,Long actorId,List<Long> departments,String actionType) {
        var route=routeAssigneeResolver.resolveRouteForReadiness(categoryId,actorId,actionType,departments);
        return evaluateResolvedRoute(route);
    }
    /** Formal callers may already have resolved and validated the exact frozen route. */
    public void requireReadyResolvedRoute(DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute route) {
        evaluateResolvedRoute(Objects.requireNonNull(route,"formal resolved approval route")).requireReady();
    }
    /** Obsolete participants are authorized by the resolved route and exact BPM task, not DCC menu permissions. */
    public void requireReadyObsoleteRoute(DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute route) {
        Objects.requireNonNull(route, "obsolete approval route");
        if (!route.nodes().stream().map(DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode::stageCode)
                .toList().equals(List.of("SUPERVISOR_REVIEW", "MATRIX_REVIEW", "MATRIX_APPROVAL"))) {
            throw exception(CONTROLLED_FILE_ROUTE_NOT_CONFIGURED);
        }
        evaluateResolvedRoute(route, false).requireReady();
    }

    public void requireReadyObsoleteParticipants(String stageCode, List<Long> userIds) {
        if (!List.of("SUPERVISOR_REVIEW", "MATRIX_REVIEW", "MATRIX_APPROVAL").contains(stageCode)) {
            throw exception(CONTROLLED_FILE_ROUTE_NOT_CONFIGURED);
        }
        requireReadyTaskParticipants(stageCode, userIds);
    }

    /** Call only after the caller validates the frozen route or exact task/department assignment. */
    public void requireReadyTaskParticipants(String stageCode, List<Long> userIds) {
        requiredPermission(stageCode); // Validate the stage without requiring a global menu permission.
        if (userIds == null || userIds.isEmpty() || userIds.stream().anyMatch(id -> id == null || id <= 0)
                || new LinkedHashSet<>(userIds).size() != userIds.size()) {
            throw exception(CONTROLLED_FILE_ROUTE_NOT_CONFIGURED);
        }
        var node = new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode(
                1, stageCode, stageCode, 1, "USER", userIds.get(0), userIds, "ALL", 100, true, userIds);
        evaluateResolvedRoute(new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute(null, List.of(node)), false)
                .requireReady();
    }

    public RouteReadinessEvaluation evaluateFrozenRoute(DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute route){
        return evaluateResolvedRoute(Objects.requireNonNull(route,"formal resolved approval route"));
    }

    public void requireReadyParticipants(String stageCode, List<Long> userIds) {
        String permission = requiredPermission(stageCode);
        Map<Long, Boolean> authorizations = signatureAuthorizationService.getAuthorizationMap(userIds);
        Map<Long, Boolean> images = resolveImageValidity(userIds);
        for (Long userId : userIds) {
            if (!permissionApi.hasAnyPermissions(userId, permission)) {
                throw exception(CONTROLLED_FILE_ROUTE_NOT_READY, "目标审批人 " + userId + " 缺少当前阶段文控权限");
            }
            if (!Boolean.TRUE.equals(authorizations.get(userId))) {
                throw exception(CONTROLLED_FILE_ROUTE_NOT_READY, "目标审批人 " + userId + " 未获电子签名授权");
            }
            if (!Boolean.TRUE.equals(images.get(userId))) {
                throw exception(CONTROLLED_FILE_ROUTE_NOT_READY, "目标审批人 " + userId + " 未配置有效签名图片");
            }
        }
    }

    private Map<Long, Boolean> resolveImageValidity(Collection<Long> userIds) {
        Map<Long, Boolean> result = new LinkedHashMap<>();
        for (Long userId : userIds) {
            try {
                if (signatureImageService.canInitializeDefaultSignatureImage(userId)) {
                    result.put(userId, true);
                    continue;
                }
                DccElectronicSignatureImageSnapshot snapshot = signatureImageService.requireActiveSnapshot(userId);
                result.put(userId, snapshot != null && snapshot.getImageId() != null
                        && snapshot.getFileId() != null && "VALID".equals(snapshot.getVerifiedStatus()));
            } catch (ServiceException | IllegalArgumentException ex) {
                result.put(userId, false);
            } catch (NoSuchKeyException ex) {
                result.put(userId, false);
            }
        }
        return result;
    }

    private DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute applySelectedSignoffUsers(
            DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute resolvedRoute,
            List<Long> selectedSignoffUserIds) {
        if (selectedSignoffUserIds == null || selectedSignoffUserIds.isEmpty()) {
            return resolvedRoute;
        }
        LinkedHashSet<Long> normalizedUserIds = selectedSignoffUserIds.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (normalizedUserIds.size() != selectedSignoffUserIds.size()) {
            throw exception(ROUTE_PREVIEW_APPROVER_NOT_FOUND);
        }
        try {
            adminUserApi.validateUserList(normalizedUserIds);
        } catch (ServiceException ex) {
            throw exception(ROUTE_PREVIEW_APPROVER_NOT_FOUND);
        }
        DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode matrixNode = resolvedRoute.nodes().stream()
                .filter(node -> DccControlledFileStageCodeEnum.MATRIX_REVIEW.getCode().equals(node.stageCode()))
                .findFirst().orElse(null);
        if (matrixNode == null || !new LinkedHashSet<>(matrixNode.resolvedUserIds()).equals(normalizedUserIds)) {
            throw exception(CONTROLLED_FILE_ROUTE_NOT_CONFIGURED);
        }
        return resolvedRoute;
    }

    private String requiredPermission(String stageCode) {
        if (DccControlledFileStageCodeEnum.SUPERVISOR_REVIEW.getCode().equals(stageCode)
                || DccControlledFileStageCodeEnum.DOC_CONTROL_REVIEW.getCode().equals(stageCode)
                || DccControlledFileStageCodeEnum.MATRIX_REVIEW.getCode().equals(stageCode)) {
            return REVIEW_PERMISSION;
        }
        if (DccControlledFileStageCodeEnum.MATRIX_APPROVAL.getCode().equals(stageCode)
                || DccControlledFileStageCodeEnum.DOC_CONTROL_APPROVAL.getCode().equals(stageCode)) {
            return APPROVE_PERMISSION;
        }
        throw exception(CONTROLLED_FILE_ROUTE_NOT_CONFIGURED);
    }

    private DccControlledFileRouteReadinessBlockerRespVO blocker(
            String reasonCode, String message,
            DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode node,
            Long userId, String userName) {
        return DccControlledFileRouteReadinessBlockerRespVO.builder()
                .reasonCode(reasonCode)
                .message(message)
                .stageNo(node.stageNo())
                .stageCode(node.stageCode())
                .stageName(node.stageName())
                .userId(userId)
                .userName(userName)
                .build();
    }

    private String userName(Long userId, AdminUserRespDTO user) {
        if (user == null) {
            return "用户#" + userId;
        }
        return StrUtil.blankToDefault(StrUtil.trim(user.getNickname()),
                StrUtil.blankToDefault(StrUtil.trim(user.getUsername()), "用户#" + userId));
    }

    private DccControlledFileRoutePreviewRespVO toPreviewNode(
            DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode node) {
        DccControlledFileRoutePreviewRespVO respVO = new DccControlledFileRoutePreviewRespVO();
        respVO.setStageNo(node.stageNo());
        respVO.setStageCode(node.stageCode());
        respVO.setStageName(node.stageName());
        respVO.setStageOrder(node.stageOrder());
        respVO.setCandidateSourceType(node.candidateSourceType());
        respVO.setCandidateSourceId(node.candidateSourceId());
        respVO.setCandidateSourceIds(node.candidateSourceIds());
        respVO.setApproveMethod(node.approveMethod());
        respVO.setApproveRatio(node.approveRatio());
        respVO.setRequireAllApprovals(node.requireAllApprovals());
        respVO.setResolvedUserIds(node.resolvedUserIds());
        return respVO;
    }

    public record RouteReadinessEvaluation(
            DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute resolvedRoute,
            DccControlledFileRouteReadinessRespVO response) {

        public DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute requireReady() {
            if (resolvedRoute == null || !Boolean.TRUE.equals(response.getReady())) {
                String summary = response.getBlockers().stream()
                        .map(blocker -> blocker.getUserName() == null
                                ? blocker.getMessage()
                                : blocker.getUserName() + "：" + blocker.getMessage())
                        .distinct()
                        .collect(Collectors.joining("；"));
                throw exception(CONTROLLED_FILE_ROUTE_NOT_READY, summary);
            }
            return resolvedRoute;
        }
    }
}
