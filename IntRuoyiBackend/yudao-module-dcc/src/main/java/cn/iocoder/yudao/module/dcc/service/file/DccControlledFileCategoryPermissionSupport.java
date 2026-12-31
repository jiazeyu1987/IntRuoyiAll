package cn.iocoder.yudao.module.dcc.service.file;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryPermissionRuleDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccFileCategoryPermissionRuleMapper;
import cn.iocoder.yudao.module.dcc.enums.DccAccessSubjectTypeEnum;
import cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum;
import cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionScopeEnum;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DccControlledFileCategoryPermissionSupport {
    @Resource private cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper projectMapper;
    @org.springframework.context.annotation.Lazy @Resource private cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderAccessService qmsAccess;

    public boolean blocksQmsRead(Long actor, DccControlledFileDO file) {
        if (file == null || file.getDccProjectCodeId() == null || !isLibrary(file.getDccProjectCodeId())) return false;
        Long id = file.getDccProjectCodeId();
        var project = DccReadRequestSnapshot.read("qmsProject." + id, () -> projectMapper.selectById(id));
        return project != null && "QMS".equals(project.getLibraryScope())
                && (!cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderAccessService.isEnabledQms(project)
                    || !qmsAccess.canBrowse(actor, file));
    }

    public boolean isLibrary(Long projectId) {
        if(projectId==null) return false;
        Long tenant=TenantContextHolder.getRequiredTenantId();
        var request=org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        String key=getClass().getName()+".library."+tenant+"."+projectId;
        if(request!=null && request.getAttribute(key,0) instanceof Boolean cached) return cached;
        var project=projectMapper.selectById(projectId);
        boolean library=project!=null && project.isLibrary() && java.util.Objects.equals(project.getTenantId(),tenant);
        if(request!=null) request.setAttribute(key,library,0);
        return library;
    }


    @Resource
    private DccFileCategoryPermissionRuleMapper permissionRuleMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PermissionApi permissionApi;
    @Resource
    private DeptApi deptApi;
    @Resource
    private DccProjectAccessService projectAccessService;

    public static final String EDIT_PERMISSION = "dcc:controlled-file:edit";
    public static final String UPLOAD_PERMISSION = "dcc:controlled-file:submit";

    public boolean isProjectLeader(Long userId, Long projectId) {
        if (userId == null || projectId == null || TenantContextHolder.isIgnore()) return false;
        var project = projectMapper.selectById(projectId);
        return project != null && !Boolean.TRUE.equals(project.getDeleted()) && !project.isLibrary()
                && "ENABLE".equals(project.getStatus())
                && java.util.Objects.equals(project.getTenantId(), TenantContextHolder.getRequiredTenantId())
                && java.util.Objects.equals(project.getProjectLeaderUserId(), userId)
                && projectAccessService.hasProjectOwner(userId, projectId);
    }

    /** Resolve authorization configuration once; callers keep file selection inside SQL. */
    public java.util.Set<Long> exactCategoryIds(Long userId, DccFileCategoryPermissionActionEnum action) {
        if (TenantContextHolder.isIgnore() || userId == null || action == null) return java.util.Set.of();
        var user = adminUserApi.getUser(userId);
        if (!DccAccessUserIdentity.isEnabledTenantUser(userId, user)) return java.util.Set.of();
        return permissionRuleMapper.selectList().stream()
                .filter(rule -> Boolean.TRUE.equals(rule.getActive()))
                .filter(rule -> StrUtil.equalsIgnoreCase(rule.getActionType(), action.getCode()))
                .filter(rule -> matchesPermissionSubject(rule, userId, user))
                .map(DccFileCategoryPermissionRuleDO::getCategoryId).filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    public java.util.Set<Long> editableCategoryIds(Long userId) {
        return userId != null && permissionApi.hasAnyPermissions(userId, EDIT_PERMISSION)
                ? exactCategoryIds(userId, DccFileCategoryPermissionActionEnum.EDIT) : java.util.Set.of();
    }

    /** Categories whose EDIT rule may extend read visibility for a user who can browse DCC. */
    public java.util.Set<Long> readableByEditCategoryIds(Long userId) {
        return userId != null && permissionApi.hasAnyPermissions(userId, EDIT_PERMISSION, UPLOAD_PERMISSION)
                ? exactCategoryIds(userId, DccFileCategoryPermissionActionEnum.EDIT) : java.util.Set.of();
    }

    public java.util.Set<Long> uploadableCategoryIds(Long userId) {
        return userId != null && permissionApi.hasAnyPermissions(userId, EDIT_PERMISSION, UPLOAD_PERMISSION)
                ? exactCategoryIds(userId, DccFileCategoryPermissionActionEnum.EDIT) : java.util.Set.of();
    }

    public boolean hasUploadProjectCategory(Long userId, Long projectId, Long categoryId) {
        if (isLibrary(projectId) && userId != null && permissionApi.hasAnyPermissions(userId, EDIT_PERMISSION))
            return projectAccessService.hasProjectEditorOrOwner(userId, projectId);
        return projectId != null
                && hasCategoryPermission(categoryId, userId, DccFileCategoryPermissionActionEnum.UPLOAD)
                && projectAccessService.hasProjectEditorOrOwner(userId, projectId);
    }

    public java.util.Set<Long> controlledImportCategoryIds(Long userId) {
        return userId != null && permissionApi.hasAnyPermissions(userId, "dcc:controlled-file:import")
                ? exactCategoryIds(userId, DccFileCategoryPermissionActionEnum.EDIT) : java.util.Set.of();
    }

    private boolean hasControlledImportReadPermission(DccControlledFileDO file, Long userId) {
        return ("ACTIVE".equals(file.getStatus()) || "CONTROLLED_PENDING_EFFECTIVE".equals(file.getStatus()))
                && controlledImportCategoryIds(userId).contains(file.getCategoryId())
                && projectAccessService.hasProjectEditorOrOwner(userId, file.getDccProjectCodeId());
    }

    public boolean hasEditableProjectCategory(Long userId, Long projectId, Long categoryId) {
        if (isLibrary(projectId)) return projectAccessService.hasProjectEditorOrOwner(userId, projectId);
        return projectId != null
                && hasCategoryPermission(categoryId, userId, DccFileCategoryPermissionActionEnum.EDIT)
                && projectAccessService.hasProjectEditorOrOwner(userId, projectId);
    }

    public boolean hasFilePermission(DccControlledFileDO file, Long userId,
                                     DccFileCategoryPermissionActionEnum action) {
        if (action == null || userId == null || file == null || Boolean.TRUE.equals(file.getDeleted()) || TenantContextHolder.isIgnore()
                || !java.util.Objects.equals(file.getTenantId(), TenantContextHolder.getTenantId())) return false;
        if (action == DccFileCategoryPermissionActionEnum.VIEW && blocksQmsRead(userId, file)) return false;
        // The formal leader can read/download this project's files, without acquiring category editing.
        if ((action == DccFileCategoryPermissionActionEnum.VIEW || action == DccFileCategoryPermissionActionEnum.DOWNLOAD)
                && isProjectLeader(userId, file.getDccProjectCodeId())) return true;
        // Upload qualification only manages the applicant's uncontrolled NEW application.
        if (action == DccFileCategoryPermissionActionEnum.UPLOAD
                && permissionApi.hasAnyPermissions(userId, UPLOAD_PERMISSION)
                && !permissionApi.hasAnyPermissions(userId, EDIT_PERMISSION)) {
            return "NEW".equals(file.getChangeType()) && java.util.Objects.equals(userId, file.getRequesterId())
                    && file.getControlledTime() == null
                    && !DccControlledFileVersionPolicy.hasRetainedControlledBodyStatus(file.getStatus())
                    && hasUploadProjectCategory(userId, file.getDccProjectCodeId(), file.getCategoryId());
        }
        if (isLibrary(file.getDccProjectCodeId()) && action != DccFileCategoryPermissionActionEnum.REVIEW
                && action != DccFileCategoryPermissionActionEnum.APPROVE) {
            return action == DccFileCategoryPermissionActionEnum.VIEW
                    ? projectAccessService.listReadableProjectIds(userId).contains(file.getDccProjectCodeId())
                    : projectAccessService.hasProjectEditorOrOwner(userId, file.getDccProjectCodeId());
        }
        if (action == DccFileCategoryPermissionActionEnum.VIEW) {
            return file.getDccProjectCodeId() != null
                    && projectAccessService.listReadableProjectIds(userId).contains(file.getDccProjectCodeId())
                    && (evaluateExact(file.getCategoryId(), userId, action).allowed()
                        || readableByEditCategoryIds(userId).contains(file.getCategoryId())
                        || hasEditableProjectCategory(userId, file.getDccProjectCodeId(), file.getCategoryId())
                        || hasControlledImportReadPermission(file, userId)
                        || DccControlledFileVersionPolicy.isCurrentControlledStatus(file.getStatus())
                            && hasUploadProjectCategory(userId, file.getDccProjectCodeId(), file.getCategoryId()));
        }
        // Frozen approval tasks authorize their actors independently of ordinary file editing.
        if (action == DccFileCategoryPermissionActionEnum.REVIEW || action == DccFileCategoryPermissionActionEnum.APPROVE)
            return evaluateExact(file.getCategoryId(), userId, action).allowed();
        // Body downloads are a separate daily permission. EDIT must not silently grant them;
        // checkout downloads are authorized by the active checkout context in the download service.
        if (action == DccFileCategoryPermissionActionEnum.DOWNLOAD)
            return evaluateExact(file.getCategoryId(), userId, action).allowed();
        return hasEditableProjectCategory(userId, file.getDccProjectCodeId(), file.getCategoryId());
    }

    public boolean hasCategoryPermission(Long categoryId, Long userId, DccFileCategoryPermissionActionEnum actionType) {
        return evaluateCategoryPermission(categoryId, userId, actionType).allowed();
    }

    public CategoryPermissionEvaluation evaluateCategoryPermission(Long categoryId, Long userId,
                                                                   DccFileCategoryPermissionActionEnum actionType) {
        return DccReadRequestSnapshot.read("categoryPermission." + categoryId + "." + userId + "." + actionType,
                () -> loadCategoryPermission(categoryId, userId, actionType));
    }

    private CategoryPermissionEvaluation loadCategoryPermission(Long categoryId, Long userId,
                                                                   DccFileCategoryPermissionActionEnum actionType) {
        if (actionType == null) return CategoryPermissionEvaluation.denied();
        if (actionType == DccFileCategoryPermissionActionEnum.REVIEW || actionType == DccFileCategoryPermissionActionEnum.APPROVE)
            return evaluateExact(categoryId, userId, actionType);
        if (actionType == DccFileCategoryPermissionActionEnum.DOWNLOAD)
            return evaluateExact(categoryId, userId, actionType);
        if (actionType == DccFileCategoryPermissionActionEnum.VIEW) {
            var view = evaluateExact(categoryId, userId, actionType);
            if (view.allowed()) return view;
        }
        boolean functionAllowed = userId != null && (actionType == DccFileCategoryPermissionActionEnum.UPLOAD
                ? permissionApi.hasAnyPermissions(userId, EDIT_PERMISSION, UPLOAD_PERMISSION)
                : permissionApi.hasAnyPermissions(userId, EDIT_PERMISSION));
        if (!functionAllowed)
            return CategoryPermissionEvaluation.denied();
        return evaluateExact(categoryId, userId, DccFileCategoryPermissionActionEnum.EDIT);
    }

    public boolean hasWorkflowTrainingPermission(Long categoryId, Long userId) {
        return evaluateExact(categoryId, userId, DccFileCategoryPermissionActionEnum.TRAINING_RECORD).allowed();
    }

    private CategoryPermissionEvaluation evaluateExact(Long categoryId, Long userId,
                                                        DccFileCategoryPermissionActionEnum actionType) {
        return DccReadRequestSnapshot.read("categoryExact." + categoryId + "." + userId + "." + actionType,
                () -> loadExact(categoryId, userId, actionType));
    }

    private CategoryPermissionEvaluation loadExact(Long categoryId, Long userId,
                                                        DccFileCategoryPermissionActionEnum actionType) {
        if (TenantContextHolder.isIgnore() || categoryId == null || userId == null || actionType == null) {
            return CategoryPermissionEvaluation.denied();
        }
        AdminUserRespDTO user = adminUserApi.getUser(userId);
        if (!DccAccessUserIdentity.isEnabledTenantUser(userId, user)) {
            return CategoryPermissionEvaluation.denied();
        }
        List<DccFileCategoryPermissionRuleDO> matchedRules = permissionRuleMapper
                .selectList(DccFileCategoryPermissionRuleDO::getCategoryId, categoryId).stream()
                .filter(rule -> Boolean.TRUE.equals(rule.getActive()))
                .filter(rule -> StrUtil.equalsIgnoreCase(rule.getActionType(), actionType.getCode()))
                .filter(rule -> matchesPermissionSubject(rule, userId, user))
                .toList();
        if (matchedRules.isEmpty()) {
            return CategoryPermissionEvaluation.denied();
        }
        boolean hasGlobalScope = matchedRules.stream()
                .anyMatch(rule -> !isProductGroupScope(rule));
        boolean hasProductGroupScope = matchedRules.stream().anyMatch(this::isProductGroupScope);
        return new CategoryPermissionEvaluation(true, hasGlobalScope, hasProductGroupScope);
    }

    private boolean matchesPermissionSubject(DccFileCategoryPermissionRuleDO rule, Long userId, AdminUserRespDTO user) {
        String subjectType = rule.getSubjectType();
        if (matchesSubjectType(subjectType, DccAccessSubjectTypeEnum.USER) && userId.equals(rule.getSubjectId())) {
            return true;
        }
        if (matchesSubjectType(subjectType, DccAccessSubjectTypeEnum.DEPT)
                && matchesDepartment(rule.getSubjectId(), user.getDeptId())) {
            return true;
        }
        if (matchesSubjectType(subjectType, DccAccessSubjectTypeEnum.POSITION)
                && user.getPostIds() != null && user.getPostIds().contains(rule.getSubjectId())) {
            return true;
        }
        return matchesSubjectType(subjectType, DccAccessSubjectTypeEnum.ROLE)
                && permissionApi.getUserRoleIdListByRoleIds(List.of(rule.getSubjectId())).contains(userId);
    }

    private boolean matchesSubjectType(String actual, DccAccessSubjectTypeEnum expected) {
        return StrUtil.equals(actual, String.valueOf(expected.getType()))
                || StrUtil.equalsIgnoreCase(actual, expected.name());
    }

    private boolean matchesDepartment(Long subjectDeptId, Long userDeptId) {
        if (subjectDeptId == null || userDeptId == null) {
            return false;
        }
        if (userDeptId.equals(subjectDeptId)) {
            return true;
        }
        return deptApi.getChildDeptList(subjectDeptId).stream()
                .anyMatch(dept -> userDeptId.equals(dept.getId()));
    }

    private boolean isProductGroupScope(DccFileCategoryPermissionRuleDO rule) {
        return StrUtil.equalsIgnoreCase(rule.getScopeType(),
                DccFileCategoryPermissionScopeEnum.PRODUCT_GROUP.getCode());
    }

    public record CategoryPermissionEvaluation(boolean allowed,
                                               boolean hasGlobalScope,
                                               boolean hasProductGroupScope) {

        public boolean productGroupScopedOnly() {
            return allowed && hasProductGroupScope && !hasGlobalScope;
        }

        public static CategoryPermissionEvaluation denied() {
            return new CategoryPermissionEvaluation(false, false, false);
        }

        public static CategoryPermissionEvaluation allowedGlobal() {
            return new CategoryPermissionEvaluation(true, true, false);
        }

        public static CategoryPermissionEvaluation allowedProductGroupScoped() {
            return new CategoryPermissionEvaluation(true, false, true);
        }
    }
}
