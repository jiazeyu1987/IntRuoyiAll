package cn.iocoder.yudao.module.dcc.service.projectcode.access;

import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectAccessRuleDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.access.DccProjectAccessRuleSaveReqVO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectAccessRuleMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.service.file.DccAccessUserIdentity;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.PostApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_PROJECT_ACCESS_DENIED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_PROJECT_ACCESS_RULE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_PROJECT_ACCESS_SUBJECT_DUPLICATE;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.PROJECT_CODE_NOT_EXISTS;

@Service
public class DccProjectAccessServiceImpl implements DccProjectAccessService {

    private static final Set<String> SUBJECT_TYPES = Set.of("USER", "DEPT", "ROLE", "POSITION");
    private static final Set<String> ACCESS_LEVELS = Set.of("OWNER", "EDIT", "VIEW");
    private static final String SUPER_ADMIN_ROLE_CODE = "super_admin";
    private static final String TENANT_ADMIN_ROLE_CODE = "tenant_admin";
    private static final String PROJECT_CODE_ADMIN_ROLE_CODE = "dcc_project_code_admin";

    @Resource
    private DccProjectAccessRuleMapper accessRuleMapper;
    @Resource
    private DccProjectCodeMapper projectCodeMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PermissionApi permissionApi;
    @Resource
    private DeptApi deptApi;
    @Resource
    private RoleApi roleApi;
    @Resource
    private PostApi postApi;

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY,
            rollbackFor = Exception.class)
    public void initializeApprovedProjectLeaderOwner(Long projectCodeId, Long selectedLeaderUserId, String reason) {
        String normalizedReason = cn.iocoder.yudao.module.bpm.approval.core.ApprovalReviewReason.normalize(reason);
        Long tenant = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        var project = projectCodeId == null ? null : projectCodeMapper.selectByIdForUpdate(projectCodeId);
        AdminUserRespDTO leader = selectedLeaderUserId == null ? null : adminUserApi.getUser(selectedLeaderUserId);
        if (project == null || !java.util.Objects.equals(project.getTenantId(), tenant)
                || !"ENABLE".equals(project.getStatus())
                || !java.util.Objects.equals(project.getProjectLeaderUserId(), selectedLeaderUserId)
                || leader == null || !java.util.Objects.equals(leader.getId(), selectedLeaderUserId)
                || !java.util.Objects.equals(leader.getTenantId(), tenant) || !Integer.valueOf(0).equals(leader.getStatus())
                || normalizedReason.isEmpty() || normalizedReason.length() > 500) {
            throw exception(DCC_PROJECT_ACCESS_RULE_INVALID);
        }
        if (!accessRuleMapper.selectListByProjectCodeId(projectCodeId).isEmpty()) {
            throw exception(DCC_PROJECT_ACCESS_RULE_INVALID);
        }
        var rule = new DccProjectAccessRuleDO();
        rule.setTenantId(tenant);
        rule.setDccProjectCodeId(projectCodeId);
        rule.setSubjectType("USER");
        rule.setSubjectId(selectedLeaderUserId);
        rule.setAccessLevel("OWNER");
        rule.setActive(true);
        rule.setChangeReason(normalizedReason);
        if (accessRuleMapper.insert(rule) != 1 || rule.getId() == null) {
            throw new IllegalStateException("approved project initial owner rule persistence incomplete");
        }
    }

    @Override
    public List<DccProjectAccessRuleDO> getProjectAccessRules(Long projectCodeId) {
        validateProjectCodeExists(projectCodeId);
        Long userId = cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        assertProjectViewerOrAbove(userId, projectCodeId);
        if (projectCodeMapper.selectById(projectCodeId).isLibrary()
                && !isProjectAdministrator(userId))
            throw exception(DCC_PROJECT_ACCESS_DENIED);
        return accessRuleMapper.selectListByProjectCodeId(projectCodeId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<DccProjectAccessRuleDO> replaceProjectAccessRules(Long projectCodeId,
                                                                  List<DccProjectAccessRuleSaveReqVO> rules) {
        validateProjectCodeExists(projectCodeId);
        if (projectCodeMapper.selectById(projectCodeId).isLibrary())
            throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400, "QMS和通用文件夹请通过系统管理的权限角色授权");
        Long userId = cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        assertProjectViewerOrAbove(userId, projectCodeId);
        // Only administrators or the formal leader of this project may manage its grants.
        if (!isProjectAdministrator(userId) && !isProjectCodeAdministrator(userId)
                && !(hasMetadataOverview(userId) && hasProjectLeader(userId, projectCodeId))) {
            throw exception(DCC_PROJECT_ACCESS_DENIED);
        }
        var project = projectCodeMapper.selectByIdForUpdate(projectCodeId);
        if (project == null) throw exception(PROJECT_CODE_NOT_EXISTS);
        List<DccProjectAccessRuleDO> normalizedRules = normalizeRules(projectCodeId, rules);
        var owners = normalizedRules.stream().filter(rule -> "OWNER".equals(rule.getAccessLevel())).toList();
        if (owners.size() != 1 || !"USER".equals(owners.get(0).getSubjectType())
                || !Boolean.TRUE.equals(owners.get(0).getActive())
                || owners.get(0).getValidFrom() != null || owners.get(0).getExpireTime() != null) {
            throw new cn.iocoder.yudao.framework.common.exception.ServiceException(DCC_PROJECT_ACCESS_RULE_INVALID.getCode(),
                    "每个项目必须且只能配置一个用户账号作为负责人，负责人须启用且不设置生效或过期时间");
        }
        var leader = adminUserApi.getUser(owners.get(0).getSubjectId());
        if (!DccAccessUserIdentity.isEnabledTenantUser(owners.get(0).getSubjectId(), leader)) {
            throw exception(DCC_PROJECT_ACCESS_RULE_INVALID);
        }
        if (projectCodeMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<DccProjectCodeDO>()
                .eq(DccProjectCodeDO::getId, projectCodeId)
                .set(DccProjectCodeDO::getProjectLeaderUserId, leader.getId())
                .set(DccProjectCodeDO::getProjectLeader, leader.getNickname())) != 1) {
            throw new IllegalStateException("项目负责人保存失败");
        }
        accessRuleMapper.deleteByProjectCodeId(projectCodeId);
        normalizedRules.forEach(rule -> {
            if (accessRuleMapper.insert(rule) != 1) throw new IllegalStateException("项目权限保存失败");
        });
        return normalizedRules;
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY, rollbackFor = Exception.class)
    public void synchronizeProjectLeaderOwner(Long projectCodeId, Long leaderUserId, String reason) {
        var existing = accessRuleMapper.selectListByProjectCodeId(projectCodeId);
        var owners = existing.stream().filter(rule -> "OWNER".equals(rule.getAccessLevel())).toList();
        if (owners.size() == 1 && "USER".equals(owners.get(0).getSubjectType())
                && java.util.Objects.equals(leaderUserId, owners.get(0).getSubjectId())
                && Boolean.TRUE.equals(owners.get(0).getActive())
                && owners.get(0).getValidFrom() == null && owners.get(0).getExpireTime() == null) return;
        var rules = new ArrayList<DccProjectAccessRuleSaveReqVO>();
        for (var rule : existing) {
            // 新负责人原有的用户授权由 OWNER 覆盖，其他人员的编辑/浏览授权保留。
            if ("OWNER".equals(rule.getAccessLevel()) || ("USER".equals(rule.getSubjectType())
                    && java.util.Objects.equals(leaderUserId, rule.getSubjectId()))) continue;
            rules.add(cn.iocoder.yudao.framework.common.util.object.BeanUtils.toBean(rule, DccProjectAccessRuleSaveReqVO.class));
        }
        var owner = new DccProjectAccessRuleSaveReqVO();
        owner.setSubjectType("USER"); owner.setSubjectId(leaderUserId); owner.setAccessLevel("OWNER");
        owner.setActive(true); owner.setChangeReason(reason);
        rules.add(owner);
        replaceProjectAccessRules(projectCodeId, rules);
    }

    private boolean hasMetadataOverview(Long userId) {
        return userId != null && !cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.isIgnore()
                && DccAccessUserIdentity.isEnabledTenantUser(userId, adminUserApi.getUser(userId))
                && permissionApi.hasAnyRoles(userId, "dcc_project_leader");
    }

    @Override
    public List<Long> listProjectMetadataIds(Long userId) {
        if (!hasMetadataOverview(userId)) return listReadableProjectIds(userId);
        Long tenant = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        return projectCodeMapper.selectList().stream()
                .filter(project -> java.util.Objects.equals(project.getTenantId(), tenant)
                        && !Boolean.TRUE.equals(project.getDeleted()) && !project.isLibrary()
                        && "ENABLE".equals(project.getStatus()))
                .map(DccProjectCodeDO::getId).toList();
    }

    @Override
    public void assertProjectMetadataReadable(Long userId, Long projectCodeId) {
        if (!listProjectMetadataIds(userId).contains(projectCodeId)) throw exception(DCC_PROJECT_ACCESS_DENIED);
    }

    @Override
    public boolean hasProjectLeader(Long userId, Long projectCodeId) {
        var project = projectCodeId == null ? null : projectCodeMapper.selectById(projectCodeId);
        return project != null && !Boolean.TRUE.equals(project.getDeleted()) && !project.isLibrary()
                && "ENABLE".equals(project.getStatus())
                && java.util.Objects.equals(project.getTenantId(), cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId())
                && java.util.Objects.equals(project.getProjectLeaderUserId(), userId)
                && hasProjectOwner(userId, projectCodeId);
    }

    @Override
    public boolean hasProjectOwner(Long userId, Long projectCodeId) {
        return hasProjectAccess(userId, projectCodeId, Set.of("OWNER"));
    }

    @Override
    public boolean hasProjectEditorOrOwner(Long userId, Long projectCodeId) {
        return hasProjectAccess(userId, projectCodeId, Set.of("OWNER", "EDIT"));
    }

    @Override
    public void assertProjectOwner(Long userId, Long projectCodeId) {
        assertProjectAccess(userId, projectCodeId, Set.of("OWNER"));
    }

    @Override
    public void assertProjectEditorOrOwner(Long userId, Long projectCodeId) {
        assertProjectAccess(userId, projectCodeId, Set.of("OWNER", "EDIT"));
    }

    @Override
    public void assertProjectMetadataEditable(Long userId, Long projectCodeId) {
        // 先验证账号、租户、项目状态及可见范围，再按基础资料维护角色授权。
        assertProjectViewerOrAbove(userId, projectCodeId);
        if (!isProjectAdministrator(userId) && !isProjectCodeAdministrator(userId)) {
            if (hasMetadataOverview(userId) && !hasProjectLeader(userId, projectCodeId))
                throw exception(DCC_PROJECT_ACCESS_DENIED);
            assertProjectEditorOrOwner(userId, projectCodeId);
        }
    }

    @Override
    public void assertProjectViewerOrAbove(Long userId, Long projectCodeId) {
        Long tenant = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        var project = projectCodeId == null || projectCodeId <= 0 ? null : projectCodeMapper.selectById(projectCodeId);
        if (project == null || !java.util.Objects.equals(project.getTenantId(), tenant)
                || !"ENABLE".equals(project.getStatus())
                || !hasProjectAccess(userId, projectCodeId, Set.of("VIEW", "EDIT", "OWNER"), tenant)) {
            throw new cn.iocoder.yudao.framework.common.exception.ServiceException(
                    DCC_PROJECT_ACCESS_DENIED.getCode(), "缺少该项目查看权限，请联系项目管理员");
        }
    }

    @Override
    public List<Long> listReadableProjectIds(Long userId) {
        return cn.iocoder.yudao.module.dcc.service.file.DccReadRequestSnapshot.read("readableProjects." + userId,
                () -> loadReadableProjectIds(userId));
    }

    private List<Long> loadReadableProjectIds(Long userId) {
        Long tenant = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        AdminUserRespDTO user = userId == null ? null : adminUserApi.getUser(userId);
        if (!DccAccessUserIdentity.isEnabledTenantUser(userId, user)) throw exception(DCC_PROJECT_ACCESS_DENIED);
        boolean administrator = isProjectAdministrator(userId);
        if (administrator || isProjectCodeAdministrator(userId)) {
            return projectCodeMapper.selectList().stream()
                    .filter(project -> java.util.Objects.equals(project.getTenantId(), tenant)
                            && "ENABLE".equals(project.getStatus()))
                    .filter(project -> administrator || !project.isLibrary()
                            || hasLibraryPermission(userId, project, Set.of("VIEW", "EDIT")))
                    .map(cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO::getId)
                    .toList();
        }
        Set<Long> roleIds = permissionApi.getUserRoleIdListByUserId(userId);
        Set<Long> deptIds = collectDeptIds(user.getDeptId());
        // Viewing is authorized by formal ACLs; correction assignments constrain correction tasks only.
        Set<Long> allowed = accessRuleMapper.selectActiveReaderRules(tenant, LocalDateTime.now()).stream()
                .filter(rule -> java.util.Objects.equals(rule.getTenantId(), tenant))
                .filter(rule -> matches(rule, userId, user, roleIds, deptIds))
                .map(DccProjectAccessRuleDO::getDccProjectCodeId)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
        var libraries = projectCodeMapper.selectList(new LambdaQueryWrapperX<DccProjectCodeDO>()
                .eq(DccProjectCodeDO::getTenantId, tenant)
                .in(DccProjectCodeDO::getLibraryScope, List.of("QMS", "GENERAL")));
        // Retired library ACLs must never keep access after a role is revoked.
        libraries.stream().map(DccProjectCodeDO::getId).forEach(allowed::remove);
        libraries.stream().filter(project -> java.util.Objects.equals(project.getTenantId(), tenant)
                        && "ENABLE".equals(project.getStatus())
                        && hasLibraryPermission(userId, project, Set.of("VIEW", "EDIT")))
                .map(DccProjectCodeDO::getId).forEach(allowed::add);
        return List.copyOf(allowed);
    }

    @Override
    public EditorScope editorScope(Long userId) {
        var user=userId==null?null:adminUserApi.getUser(userId);
        if(!DccAccessUserIdentity.isEnabledTenantUser(userId,user))return new EditorScope(false,Set.of(),false,false);
        if(isProjectAdministrator(userId))return new EditorScope(true,Set.of(),true,true);
        Long tenant=cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        Set<Long> roleIds=permissionApi.getUserRoleIdListByUserId(userId),deptIds=collectDeptIds(user.getDeptId());
        Set<Long> ids=accessRuleMapper.selectActiveReaderRules(tenant,LocalDateTime.now()).stream()
                .filter(rule->java.util.Objects.equals(tenant,rule.getTenantId()))
                .filter(rule->"EDIT".equalsIgnoreCase(rule.getAccessLevel()) || "OWNER".equalsIgnoreCase(rule.getAccessLevel()))
                .filter(rule->matches(rule,userId,user,roleIds,deptIds))
                .map(DccProjectAccessRuleDO::getDccProjectCodeId).filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        return new EditorScope(false,ids,permissionApi.hasAnyPermissions(userId,"dcc:library:qms:edit"),permissionApi.hasAnyPermissions(userId,"dcc:library:general:edit"));
    }

    private void assertProjectAccess(Long userId, Long projectCodeId, Set<String> allowedAccessLevels) {
        if (!hasProjectAccess(userId, projectCodeId, allowedAccessLevels)) {
            throw projectAccessDenied(userId, projectCodeId, allowedAccessLevels);
        }
    }

    private cn.iocoder.yudao.framework.common.exception.ServiceException projectAccessDenied(
            Long userId, Long projectCodeId, Set<String> requiredLevels) {
        Long tenant = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        var project = projectCodeId == null || projectCodeId <= 0 ? null : projectCodeMapper.selectById(projectCodeId);
        // Formal project viewing permission determines whether the project's identity can be disclosed.
        boolean visible = project != null && java.util.Objects.equals(project.getTenantId(), tenant)
                && "ENABLE".equals(project.getStatus())
                && hasProjectAccess(userId, projectCodeId, Set.of("VIEW", "EDIT", "OWNER"), tenant);
        String level = requiredLevels.contains("VIEW") ? "查看"
                : requiredLevels.contains("EDIT") ? "编辑" : "所有者";
        String target = visible ? "项目【" + project.getProjectCode() + " / " + project.getProjectName() + "】" : "该项目";
        return new cn.iocoder.yudao.framework.common.exception.ServiceException(
                DCC_PROJECT_ACCESS_DENIED.getCode(), "缺少" + target + level + "权限，请联系项目管理员");
    }

    private boolean hasProjectAccess(Long userId, Long projectCodeId, Set<String> allowedAccessLevels) {
        return hasProjectAccess(userId, projectCodeId, allowedAccessLevels,
                cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId());
    }

    private boolean hasProjectAccess(Long userId, Long projectCodeId, Set<String> allowedAccessLevels, Long requiredTenant) {
        return cn.iocoder.yudao.module.dcc.service.file.DccReadRequestSnapshot.read(
                "projectAccess." + requiredTenant + "." + userId + "." + projectCodeId + "."
                        + allowedAccessLevels.stream().sorted().toList(),
                () -> loadProjectAccess(userId, projectCodeId, allowedAccessLevels, requiredTenant));
    }

    private boolean loadProjectAccess(Long userId, Long projectCodeId, Set<String> allowedAccessLevels, Long requiredTenant) {
        if (userId == null || projectCodeId == null) {
            return false;
        }
        AdminUserRespDTO user = adminUserApi.getUser(userId);
        if (!DccAccessUserIdentity.isEnabledTenantUser(userId, user)) {
            return false;
        }
        if (isProjectAdministrator(userId)) {
            var project = projectCodeMapper.selectById(projectCodeId);
            return project != null && java.util.Objects.equals(project.getTenantId(), requiredTenant);
        }
        var project = projectCodeMapper.selectById(projectCodeId);
        if (project != null && project.isLibrary()) {
            return java.util.Objects.equals(project.getTenantId(), requiredTenant)
                    && "ENABLE".equals(project.getStatus())
                    && hasLibraryPermission(userId, project, allowedAccessLevels);
        }
        // Project-code administrators can discover projects without an individual ACL or assignment.
        // This grants viewing only; editor and owner checks still require formal project rules.
        if (allowedAccessLevels.contains("VIEW") && isProjectCodeAdministrator(userId)) {
            return project != null && java.util.Objects.equals(project.getTenantId(), requiredTenant)
                    && "ENABLE".equals(project.getStatus());
        }
        LocalDateTime now = LocalDateTime.now();
        Set<Long> roleIds = permissionApi.getUserRoleIdListByUserId(userId);
        Set<Long> deptIds = collectDeptIds(user.getDeptId());
        return accessRuleMapper.selectActiveRules(projectCodeId, now).stream()
                .filter(rule -> java.util.Objects.equals(rule.getTenantId(), requiredTenant))
                .filter(rule -> rule.getAccessLevel() != null
                        && allowedAccessLevels.stream().anyMatch(level -> level.equalsIgnoreCase(rule.getAccessLevel())))
                .anyMatch(rule -> matches(rule, userId, user, roleIds, deptIds));
    }

    private boolean hasLibraryPermission(Long userId, DccProjectCodeDO project, Set<String> levels) {
        String view, edit;
        switch (project.getLibraryScope()) {
            case "QMS" -> { view = "dcc:library:qms:view"; edit = "dcc:library:qms:edit"; }
            case "GENERAL" -> { view = "dcc:library:general:view"; edit = "dcc:library:general:edit"; }
            default -> { return false; }
        }
        if (levels.contains("VIEW")) return permissionApi.hasAnyPermissions(userId, view, edit);
        return levels.contains("EDIT") && permissionApi.hasAnyPermissions(userId, edit);
    }

    /** Administrators own all projects in their tenant, including newly created projects. */
    private boolean isProjectAdministrator(Long userId) {
        return permissionApi.hasAnyRoles(userId, SUPER_ADMIN_ROLE_CODE, TENANT_ADMIN_ROLE_CODE);
    }

    private boolean isProjectCodeAdministrator(Long userId) {
        return permissionApi.hasAnyRoles(userId, PROJECT_CODE_ADMIN_ROLE_CODE);
    }

    private boolean matches(DccProjectAccessRuleDO rule, Long userId, AdminUserRespDTO user,
                            Set<Long> roleIds, Set<Long> deptIds) {
        String type = rule.getSubjectType();
        if ("USER".equalsIgnoreCase(type)) return userId.equals(rule.getSubjectId());
        if ("DEPT".equalsIgnoreCase(type)) return deptIds.contains(rule.getSubjectId());
        if ("ROLE".equalsIgnoreCase(type)) return roleIds.contains(rule.getSubjectId());
        if ("POSITION".equalsIgnoreCase(type)) {
            return user.getPostIds() != null && user.getPostIds().contains(rule.getSubjectId());
        }
        return false;
    }

    private Set<Long> collectDeptIds(Long deptId) {
        Set<Long> ids = new HashSet<>();
        Long current = deptId;
        while (current != null && current > 0 && ids.add(current)) {
            DeptRespDTO dept = deptApi.getDept(current);
            current = dept == null ? null : dept.getParentId();
        }
        return ids;
    }

    private void validateProjectCodeExists(Long projectCodeId) {
        if (projectCodeId == null || projectCodeMapper.selectById(projectCodeId) == null) {
            throw exception(PROJECT_CODE_NOT_EXISTS);
        }
    }

    private List<DccProjectAccessRuleDO> normalizeRules(Long projectCodeId,
                                                        List<DccProjectAccessRuleSaveReqVO> rules) {
        if (rules == null || (rules.isEmpty() && !projectCodeMapper.selectById(projectCodeId).isLibrary())) {
            throw exception(DCC_PROJECT_ACCESS_RULE_INVALID);
        }
        List<DccProjectAccessRuleDO> normalizedRules = new ArrayList<>(rules.size());
        Set<List<Object>> activeSubjects = new HashSet<>();
        for (DccProjectAccessRuleSaveReqVO rule : rules) {
            DccProjectAccessRuleDO normalized = normalizeRule(projectCodeId, rule);
            if (Boolean.TRUE.equals(normalized.getActive())
                    && !activeSubjects.add(List.of(normalized.getSubjectType(), normalized.getSubjectId()))) {
                throw exception(DCC_PROJECT_ACCESS_SUBJECT_DUPLICATE);
            }
            normalizedRules.add(normalized);
        }
        return normalizedRules;
    }

    private DccProjectAccessRuleDO normalizeRule(Long projectCodeId, DccProjectAccessRuleSaveReqVO rule) {
        if (rule == null || rule.getSubjectId() == null || rule.getSubjectId() <= 0) {
            throw exception(DCC_PROJECT_ACCESS_RULE_INVALID);
        }
        String subjectType = normalizeToken(rule.getSubjectType(), SUBJECT_TYPES);
        String accessLevel = normalizeToken(rule.getAccessLevel(), ACCESS_LEVELS);
        if (subjectType == null || accessLevel == null || rule.getActive() == null) {
            throw exception(DCC_PROJECT_ACCESS_RULE_INVALID);
        }
        LocalDateTime validFrom = rule.getValidFrom();
        LocalDateTime expireTime = rule.getExpireTime();
        if (validFrom != null && expireTime != null && !expireTime.isAfter(validFrom)) {
            throw exception(DCC_PROJECT_ACCESS_RULE_INVALID);
        }
        String changeReason = rule.getChangeReason() == null ? null : rule.getChangeReason().trim();
        List<Long> subjectIds = List.of(rule.getSubjectId());
        switch (subjectType) {
            case "USER" -> adminUserApi.validateUserList(subjectIds);
            case "DEPT" -> deptApi.validateDeptList(subjectIds);
            case "ROLE" -> roleApi.validRoleList(subjectIds);
            case "POSITION" -> postApi.validPostList(subjectIds);
            default -> throw exception(DCC_PROJECT_ACCESS_RULE_INVALID);
        }
        DccProjectAccessRuleDO accessRule = new DccProjectAccessRuleDO();
        accessRule.setDccProjectCodeId(projectCodeId);
        accessRule.setSubjectType(subjectType);
        accessRule.setSubjectId(rule.getSubjectId());
        accessRule.setAccessLevel(accessLevel);
        accessRule.setActive(rule.getActive());
        accessRule.setValidFrom(validFrom);
        accessRule.setExpireTime(expireTime);
        accessRule.setChangeReason(changeReason);
        return accessRule;
    }

    private String normalizeToken(String value, Set<String> allowedValues) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().toUpperCase();
        return allowedValues.contains(normalized) ? normalized : null;
    }

}
