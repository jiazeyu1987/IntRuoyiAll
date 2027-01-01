package cn.iocoder.yudao.module.system.service.permission;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.ErpDataPermission;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.system.dal.mysql.tenant.TenantMapper;
import cn.iocoder.yudao.module.system.controller.admin.permission.vo.menu.MenuListReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantDO;
import cn.iocoder.yudao.module.system.enums.permission.RoleTypeEnum;
import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleMenuDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.UserRoleDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.RoleMenuMapper;
import cn.iocoder.yudao.module.system.dal.mysql.permission.UserRoleMapper;
import cn.iocoder.yudao.module.system.dal.mysql.permission.RoleMapper;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.dal.redis.RedisKeyConstants;
import cn.iocoder.yudao.module.system.enums.permission.DataScopeEnum;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Suppliers;
import com.google.common.collect.Sets;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Supplier;
import java.util.function.Predicate;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.SystemEntitlementGrantDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.TemporaryRoleGrantDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.SystemEntitlementGrantMapper;
import cn.iocoder.yudao.module.system.dal.mysql.permission.TemporaryRoleGrantMapper;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.*;

/**
 * 权限 Service 实现类
 *
 * @author 瑛泰源码
 */
@Service
@Slf4j
public class PermissionServiceImpl implements PermissionService {

    @Resource
    private cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi approvalAuthority;

    private static final Pattern LOG_PERMISSION_PATTERN = Pattern.compile("(^|[:\\-])log([:\\-]|$)");
    private static final String EDHR_AUDITOR_ROLE_CODE = "edhr_auditor";

    @Resource
    private RoleMenuMapper roleMenuMapper;
    @Resource
    private UserRoleMapper userRoleMapper;

    @Resource
    private RoleService roleService;
    @Resource
    private MenuService menuService;
    @Resource
    private DeptService deptService;
    @Resource
    private AdminUserService userService;
    @Resource
    private SystemEntitlementService systemEntitlementService;
    @Resource
    private TemporaryRoleGrantService temporaryRoleGrantService;
    @Resource
    private PermissionCommandProtocol permissionCommandProtocol;
    @Resource
    private RoleMapper roleMapper;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private TenantMapper tenantMapper;
    @Resource
    private TenantCommonMenuService commonMenuService;
    @Resource
    private SystemEntitlementGrantMapper entitlementGrantMapper;
    @Resource
    private TemporaryRoleGrantMapper temporaryRoleGrantMapper;

    @Override
    public boolean hasAnyPermissions(Long userId, String... permissions) {
        return hasAnyPermissions(userId, permissions,
                permission -> systemEntitlementService.hasAnyPermission(userId, permission),
                () -> getEnablePermanentRoleListByUserIdFromCache(userId),
                () -> commonMenuService.effective(userId),
                () -> getEnableTemporaryRoleListByUserId(userId), this::hasAnyPermission,
                roles -> roleService.hasAnySuperAdmin(convertSet(roles, RoleDO::getId)));
    }

    private boolean hasAnyPermissions(Long userId, String[] permissions, Predicate<String> entitlement,
                                      Supplier<List<RoleDO>> permanentRoleSupplier,
                                      Supplier<List<MenuDO>> commonMenuSupplier,
                                      Supplier<List<RoleDO>> temporaryRoleSupplier,
                                      BiPredicate<List<RoleDO>, String> rolePermission,
                                      Predicate<List<RoleDO>> superAdmin) {
        // 如果为空，说明已经有权限
        if (ArrayUtil.isEmpty(permissions)) {
            return true;
        }

        permissions = filterPlatformPermissions(userId, permissions);
        if (permissions.length == 0) return false;

        // 情况一：动态权益优先判断。无静态角色的责任型用户也可能拥有最小入口权限。
        for (String permission : permissions) {
            // 集团证照明细只允许通过指定角色访问，动态权益和租户通用菜单不能单独放行。
            if (!REGISTRATION_DASHBOARD.equals(permission) && entitlement.test(permission)) {
                return true;
            }
        }

        // 情况二：先判断用户永久角色，永久角色可放行时不记录临时权限使用
        List<RoleDO> permanentRoles = permanentRoleSupplier.get();
        for (String permission : permissions) {
            if (rolePermission.test(permanentRoles, permission)) {
                return true;
            }
        }

        // 情况三：如果永久角色是超管，也说明有权限
        if (CollUtil.isNotEmpty(permanentRoles)
                && superAdmin.test(permanentRoles)
                && Arrays.stream(permissions).anyMatch(permission -> !REGISTRATION_DASHBOARD.equals(permission)
                        && !ErpDataPermission.requiresExplicitGrant(permission))) {
            return true;
        }

        Set<String> requested = new HashSet<>(Arrays.asList(permissions));
        requested.remove(REGISTRATION_DASHBOARD);
        if (commonMenuSupplier.get().stream().anyMatch(menu -> requested.contains(menu.getPermission()))) return true;

        // 情况四：永久角色无法放行时，才判断临时角色并记录使用审计
        List<RoleDO> temporaryRoles = temporaryRoleSupplier.get();
        if (CollUtil.isEmpty(temporaryRoles)) {
            return false;
        }
        for (String permission : permissions) {
            if (rolePermission.test(temporaryRoles, permission)) {
                temporaryRoleGrantService.recordPermissionUse(userId, permission);
                return true;
            }
        }
        return false;
    }

    @Override
    @DataPermission(enable = false)
    public Set<Long> getUserIdsWithAllPermissions(Collection<Long> userIds, String... permissions) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (CollUtil.isEmpty(userIds)) return Set.of();
        Objects.requireNonNull(permissions, "permissions");
        List<AdminUserDO> users = adminUserMapper.selectList(new LambdaQueryWrapperX<AdminUserDO>()
                .eq(AdminUserDO::getTenantId, tenantId)
                .eq(AdminUserDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .in(AdminUserDO::getId, userIds));
        Set<Long> enabledIds = convertSet(users, AdminUserDO::getId);
        if (enabledIds.isEmpty() || permissions.length == 0) return enabledIds;

        // Load user-specific grants once per candidate request. Nothing is cached across requests.
        Map<Long, Set<String>> entitlements = entitlementGrantMapper.selectList(
                new LambdaQueryWrapperX<SystemEntitlementGrantDO>()
                        .eq(SystemEntitlementGrantDO::getTenantId, tenantId)
                        .eq(SystemEntitlementGrantDO::getStatus, "ACTIVE")
                        .in(SystemEntitlementGrantDO::getResolvedUserId, enabledIds)
                        .in(SystemEntitlementGrantDO::getPermissionCode, Arrays.asList(permissions)))
                .stream().collect(Collectors.groupingBy(SystemEntitlementGrantDO::getResolvedUserId,
                        Collectors.mapping(SystemEntitlementGrantDO::getPermissionCode, Collectors.toSet())));
        List<UserRoleDO> permanentGrants = new ArrayList<>(userRoleMapper.selectList(new LambdaQueryWrapperX<UserRoleDO>()
                .eq(UserRoleDO::getTenantId, tenantId).in(UserRoleDO::getUserId, enabledIds)));
        permanentGrants.addAll(userRoleMapper.departmentMembers(tenantId, null, enabledIds));
        LocalDateTime now = LocalDateTime.now();
        List<TemporaryRoleGrantDO> temporaryGrants = temporaryRoleGrantMapper.selectList(
                new LambdaQueryWrapperX<TemporaryRoleGrantDO>()
                        .eq(TemporaryRoleGrantDO::getTenantId, tenantId)
                        .in(TemporaryRoleGrantDO::getUserId, enabledIds)
                        .eq(TemporaryRoleGrantDO::getStatus, "ACTIVE")
                        .le(TemporaryRoleGrantDO::getEffectiveTime, now)
                        .gt(TemporaryRoleGrantDO::getExpireTime, now));
        Set<Long> roleIds = new HashSet<>(convertSet(permanentGrants, UserRoleDO::getRoleId));
        roleIds.addAll(convertSet(temporaryGrants, TemporaryRoleGrantDO::getRoleId));
        Map<Long, RoleDO> roles = roleIds.isEmpty() ? Map.of() : roleService.getRoleListFromCache(roleIds).stream()
                .filter(role -> CommonStatusEnum.isEnable(role.getStatus()))
                .collect(Collectors.toMap(RoleDO::getId, role -> role));
        Map<Long, List<RoleDO>> permanentRoles = candidateRoles(permanentGrants.stream().collect(
                Collectors.groupingBy(UserRoleDO::getUserId,
                        Collectors.mapping(UserRoleDO::getRoleId, Collectors.toSet()))), roles);
        Map<Long, List<RoleDO>> temporaryRoles = candidateRoles(temporaryGrants.stream().collect(
                Collectors.groupingBy(TemporaryRoleGrantDO::getUserId,
                        Collectors.mapping(TemporaryRoleGrantDO::getRoleId, Collectors.toSet()))), roles);
        // Enabled users of one tenant share common menus. Preserve the actor and package checks.
        Supplier<List<MenuDO>> commonMenus = Suppliers.memoize(() -> commonMenuService.effective(users.get(0).getId()));
        Map<List<RoleDO>, Map<String, Boolean>> rolePermissions = new HashMap<>();
        BiPredicate<List<RoleDO>, String> checkRoles = (userRoles, permission) -> rolePermissions
                .computeIfAbsent(userRoles, ignored -> new HashMap<>())
                .computeIfAbsent(permission, ignored -> hasAnyPermission(userRoles, permission));
        Map<List<RoleDO>, Boolean> superAdmins = new HashMap<>();
        Predicate<List<RoleDO>> checkSuperAdmin = userRolesList -> superAdmins.computeIfAbsent(userRolesList,
                ignored -> roleService.hasAnySuperAdmin(convertSet(userRolesList, RoleDO::getId)));
        Set<Long> result = new LinkedHashSet<>();
        for (Long userId : enabledIds) {
            boolean eligible = Arrays.stream(permissions).allMatch(permission -> hasAnyPermissions(userId,
                    new String[]{permission}, entitlements.getOrDefault(userId, Set.of())::contains,
                    () -> permanentRoles.getOrDefault(userId, List.of()), commonMenus,
                    () -> temporaryRoles.getOrDefault(userId, List.of()), checkRoles, checkSuperAdmin));
            if (eligible) result.add(userId);
        }
        return result;
    }

    private Map<Long, List<RoleDO>> candidateRoles(Map<Long, Set<Long>> grants, Map<Long, RoleDO> roles) {
        Map<Long, List<RoleDO>> result = new HashMap<>();
        grants.forEach((userId, ids) -> result.put(userId, ids.stream().sorted()
                .map(roles::get).filter(Objects::nonNull).toList()));
        return result;
    }

    private String[] filterPlatformPermissions(Long userId, String[] permissions) {
        if (Arrays.stream(permissions).noneMatch(PlatformConfigurationAccess::isPlatformPermission)) return permissions;
        Long tenantId = TenantContextHolder.getTenantId();
        var user = SecurityFrameworkUtils.getLoginUser();
        TenantDO tenant = user != null && tenantId != null ? tenantMapper.selectById(tenantId) : null;
        if (PlatformConfigurationAccess.isPlatformContext(user, userId, tenantId, tenant)) return permissions;
        // Apply before dynamic grants, permanent super-admin and temporary role checks.
        return Arrays.stream(permissions).filter(permission -> !PlatformConfigurationAccess.isPlatformPermission(permission))
                .toArray(String[]::new);
    }

    @Override
    public boolean hasAnyPermissionsInRoles(Collection<Long> roleIds, String... permissions) {
        if (CollectionUtil.isEmpty(roleIds) || ArrayUtil.isEmpty(permissions)) {
            return false;
        }
        permissions = filterPlatformPermissions(SecurityFrameworkUtils.getLoginUserId(), permissions);
        if (permissions.length == 0) return false;
        List<RoleDO> roles = new ArrayList<>(roleService.getRoleListFromCache(roleIds));
        roles.removeIf(role -> !CommonStatusEnum.ENABLE.getStatus().equals(role.getStatus()));
        if (CollUtil.isEmpty(roles)) {
            return false;
        }
        for (String permission : permissions) {
            if (hasAnyPermission(roles, permission)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断指定角色，是否拥有该 permission 权限
     *
     * @param roles 指定角色数组
     * @param permission 权限标识
     * @return 是否拥有
     */
    private boolean hasAnyPermission(List<RoleDO> roles, String permission) {
        if (REGISTRATION_DASHBOARD.equals(permission)) {
            return canViewRegistrationDashboard(roles);
        }
        if (DOCUMENT_DASHBOARD.equals(permission) && executiveDocumentGrant(roles)) {
            return true;
        }
        List<Long> menuIds = menuService.getMenuIdListByPermissionFromCache(permission);
        // 采用严格模式，如果权限找不到对应的 Menu 的话，也认为没有权限
        if (CollUtil.isEmpty(menuIds)) {
            return false;
        }

        if (TenantAdminBusinessPolicy.isTenantAdmin(roles)
                && TenantAdminBusinessPolicy.isBusinessPermission(permission)
                && !ErpDataPermission.requiresExplicitGrant(permission)) {
            // 业务管理员的自动授权只能覆盖当前租户套餐已开通的菜单。
            return menuService.getMenuListByTenant(new MenuListReqVO()).stream()
                    .filter(menu -> menuIds.contains(menu.getId()))
                    .anyMatch(TenantAdminBusinessPolicy::isBusinessMenu);
        }

        // 原五类角色不再承载 ERP 数据权限，套餐刷新或旧配置导入也不能恢复它们。
        Set<Long> roleIds = roles.stream()
                // 集团管理层仅提供看板，其他角色的业务授权仍独立生效。
                .filter(role -> !EXECUTIVE_VIEWER.equals(role.getCode()))
                .filter(role -> !ErpDataPermission.requiresExplicitGrant(permission)
                        || !ErpDataPermission.LEGACY_ROLES.contains(role.getCode()))
                .map(RoleDO::getId).collect(java.util.stream.Collectors.toSet());
        if (roleIds.isEmpty()) return false;
        for (Long menuId : menuIds) {
            // 获得拥有该菜单的角色编号集合
            Set<Long> menuRoleIds = getSelf().getMenuRoleIdListByMenuIdFromCache(menuId);
            // 如果有交集，说明有权限
            if (CollUtil.containsAny(menuRoleIds, roleIds)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hasExecutiveDocumentDashboard(Long userId) {
        return userId != null && executiveDocumentGrant(getEnableUserRoleListByUserIdFromCache(userId));
    }

    // 不能把其他角色的看板授权与集团管理层身份拼接成全租户数据权限。
    private boolean executiveDocumentGrant(List<RoleDO> roles) {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null || TenantContextHolder.isIgnore()) return false;
        Set<Long> viewerIds = roles.stream()
                .filter(role -> EXECUTIVE_VIEWER.equals(role.getCode()) && tenantId.equals(role.getTenantId())
                        && CommonStatusEnum.isEnable(role.getStatus()))
                .map(RoleDO::getId).collect(java.util.stream.Collectors.toSet());
        if (viewerIds.isEmpty()) return false;
        return menuService.getMenuListByTenant(new MenuListReqVO()).stream()
                .filter(menu -> DOCUMENT_DASHBOARD.equals(menu.getPermission())
                        && CommonStatusEnum.isEnable(menu.getStatus()))
                .anyMatch(menu -> CollUtil.containsAny(viewerIds,
                        getSelf().getMenuRoleIdListByMenuIdFromCache(menu.getId())));
    }

    private boolean canViewRegistrationDashboard(List<RoleDO> roles) {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null || roles.isEmpty()) return false;
        List<RoleDO> localRoles = roles.stream()
                .filter(role -> tenantId.equals(role.getTenantId()))
                .toList();
        boolean admin = TenantAdminBusinessPolicy.isTenantAdmin(localRoles)
                || localRoles.stream().anyMatch(role -> RoleCodeEnum.isSuperAdmin(role.getCode()));
        Set<Long> viewerRoleIds = localRoles.stream()
                .filter(role -> REGISTRATION_MANAGER.equals(role.getCode()) || EXECUTIVE_VIEWER.equals(role.getCode()))
                .map(RoleDO::getId).collect(Collectors.toSet());
        if (!admin && viewerRoleIds.isEmpty()) return false;
        // 管理员随套餐开通。其他人必须由注册部经理或集团管理层角色本身获得看板菜单。
        return menuService.getMenuListByTenant(new MenuListReqVO()).stream()
                .filter(menu -> REGISTRATION_DASHBOARD.equals(menu.getPermission())
                        && CommonStatusEnum.isEnable(menu.getStatus()))
                .anyMatch(menu -> admin || CollUtil.containsAny(viewerRoleIds,
                        getSelf().getMenuRoleIdListByMenuIdFromCache(menu.getId())));
    }

    @Override
    public boolean hasAnyRoles(Long userId, String... roles) {
        // 如果为空，说明已经有权限
        if (ArrayUtil.isEmpty(roles)) {
            return true;
        }

        // 获得当前登录的角色。如果为空，说明没有权限
        List<RoleDO> roleList = getEnableUserRoleListByUserIdFromCache(userId);
        if (CollUtil.isEmpty(roleList)) {
            return false;
        }

        // 判断是否有角色
        Set<String> userRoles = convertSet(roleList, RoleDO::getCode);
        return CollUtil.containsAny(userRoles, Sets.newHashSet(roles));
    }

    @Override
    public boolean hasAnyRolesOrSuperAdmin(Long userId, String... roles) {
        List<RoleDO> roleList = getEnableUserRoleListByUserIdFromCache(userId);
        if (CollUtil.isEmpty(roleList)) {
            return false;
        }
        Set<Long> roleIds = convertSet(roleList, RoleDO::getId);
        if (roleService.hasAnySuperAdmin(roleIds)) {
            return true;
        }
        if (ArrayUtil.isEmpty(roles)) {
            return true;
        }
        Set<String> userRoles = convertSet(roleList, RoleDO::getCode);
        return CollUtil.containsAny(userRoles, Sets.newHashSet(roles));
    }

    // ========== 角色-菜单的相关方法  ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    @Caching(evict = {
            @CacheEvict(cacheResolver = "roleMenuTimingCacheResolver", value = RedisKeyConstants.MENU_ROLE_ID_LIST,
            allEntries = true),
            @CacheEvict(cacheResolver = "roleMenuTimingCacheResolver", value = RedisKeyConstants.PERMISSION_MENU_ID_LIST,
            allEntries = true) // allEntries 清空所有缓存，主要一次更新涉及到的 menuIds 较多，反倒批量会更快
    })
    public void assignRoleMenu(Long roleId, Set<Long> menuIds, String reason, String idempotencyKey) {
        long started = System.nanoTime();
        requirePermissionCommandEvidence(reason, idempotencyKey);
        Map<String, Object> requested = permissionSetState("roleId", roleId, "menuIds", menuIds);
        var command = permissionCommandProtocol.begin("system.permission.role-menu.assign", roleId,
                reason, idempotencyKey, requested);
        RoleMenuTiming.mark("command-begin", started, command.tenantId(), roleId, command.key());
        RoleMenuTiming.trackCommit(command.tenantId(), roleId, command.key());
        applyRoleMenu(command, roleId, menuIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @Caching(evict = {
            @CacheEvict(cacheResolver = "roleMenuTimingCacheResolver", value = RedisKeyConstants.MENU_ROLE_ID_LIST, allEntries = true),
            @CacheEvict(cacheResolver = "roleMenuTimingCacheResolver", value = RedisKeyConstants.PERMISSION_MENU_ID_LIST, allEntries = true)
    })
    public void assignTenantRoleMenu(Long tenantId, Long roleId, Set<Long> menuIds, String managementPermission,
                                     String reason, String idempotencyKey) {
        long started = System.nanoTime();
        requireTenantAdministration(tenantId, managementPermission);
        var command = permissionCommandProtocol.beginTenantAdministration("system.permission.role-menu.assign", roleId,
                reason, idempotencyKey, permissionSetState("roleId", roleId, "menuIds", menuIds), tenantId, managementPermission);
        RoleMenuTiming.mark("command-begin", started, command.tenantId(), roleId, command.key());
        RoleMenuTiming.trackCommit(command.tenantId(), roleId, command.key());
        applyRoleMenu(command, roleId, menuIds);
    }

    private void applyRoleMenu(PermissionCommandProtocol.Command command, Long roleId, Set<Long> menuIds) {
        if (command.replayed()) return;
        long started = System.nanoTime();
        var authority = approvalAuthority.lockTenantApprovalAuthority(command.tenantId());
        requirePermissionRole(command.tenantId(), roleId);
        // 获得角色拥有菜单编号
        Set<Long> dbMenuIds = convertSet(roleMenuMapper.selectPermissionRowsForUpdate(command.tenantId(), roleId), RoleMenuDO::getMenuId);
        Set<Long> beforeMenuIds = sortedLongSet(dbMenuIds);
        started = RoleMenuTiming.mark("authority-and-menu-locks", started, command.tenantId(), roleId, command.key());
        // 计算新增和删除的菜单编号
        Set<Long> menuIdList = CollUtil.emptyIfNull(menuIds);
        Collection<Long> createMenuIds = CollUtil.subtract(menuIdList, dbMenuIds);
        Collection<Long> deleteMenuIds = CollUtil.subtract(dbMenuIds, menuIdList);
        // 执行新增和删除。对于已经授权的菜单，不用做任何处理
        if (CollUtil.isNotEmpty(createMenuIds)) {
            roleMenuMapper.insertBatch(CollectionUtils.convertList(createMenuIds, menuId -> {
                RoleMenuDO entity = new RoleMenuDO();
                entity.setRoleId(roleId);
                entity.setMenuId(menuId);
                entity.setTenantId(command.tenantId());
                return entity;
            }));
        }
        started = RoleMenuTiming.mark("insert-menus", started, command.tenantId(), roleId, command.key());
        if (CollUtil.isNotEmpty(deleteMenuIds)) {
            roleMenuMapper.deleteListByRoleIdAndMenuIds(roleId, deleteMenuIds);
        }
        started = RoleMenuTiming.mark("delete-menus", started, command.tenantId(), roleId, command.key());
        var persisted = convertSet(roleMenuMapper.selectPermissionRowsForUpdate(command.tenantId(), roleId), RoleMenuDO::getMenuId);
        approvalAuthority.incrementLockedAuthorityRevision(command.tenantId(), authority.revision());
        RoleMenuTiming.mark("reread-and-revision", started, command.tenantId(), roleId, command.key());
        log.info("permission.role-menu changes tenantId={} roleId={} requestId={} addedCount={} removedCount={}",
                command.tenantId(), roleId, command.key(), createMenuIds.size(), deleteMenuIds.size());
        permissionCommandProtocol.finish(command,
                permissionSetState("roleId", roleId, "menuIds", beforeMenuIds),
                permissionSetState("roleId", roleId, "menuIds", persisted));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @Caching(evict = {
            @CacheEvict(value = RedisKeyConstants.MENU_ROLE_ID_LIST,
                    allEntries = true), // allEntries 清空所有缓存，此处无法方便获得 roleId 对应的 menu 缓存们
            @CacheEvict(value = RedisKeyConstants.USER_ROLE_ID_LIST,
                    allEntries = true) // allEntries 清空所有缓存，此处无法方便获得 roleId 对应的 user 缓存们
    })
    public void processRoleDeleted(Long roleId) {
        // 标记删除 UserRole
        userRoleMapper.deleteListByRoleId(roleId);
        userRoleMapper.clearDepartments(TenantContextHolder.getRequiredTenantId(), roleId);
        userRoleMapper.clearExclusions(TenantContextHolder.getRequiredTenantId(), roleId);
        // 标记删除 RoleMenu
        roleMenuMapper.deleteListByRoleId(roleId);
    }

    @Override
    @CacheEvict(value = RedisKeyConstants.MENU_ROLE_ID_LIST, key = "#menuId")
    public void processMenuDeleted(Long menuId) {
        roleMenuMapper.deleteListByMenuId(menuId);
    }

    @Override
    public Set<Long> getRoleMenuListByRoleId(Collection<Long> roleIds) {
        if (CollUtil.isEmpty(roleIds)) {
            return Collections.emptySet();
        }

        List<RoleDO> roles = new ArrayList<>(roleService.getRoleListFromCache(roleIds));
        roles.removeIf(role -> !CommonStatusEnum.ENABLE.getStatus().equals(role.getStatus()));
        if (roles.isEmpty()) return Collections.emptySet();
        boolean tenantAdmin = TenantAdminBusinessPolicy.isTenantAdmin(roles);
        List<MenuDO> allMenus = tenantAdmin
                ? menuService.getMenuListByTenant(new MenuListReqVO())
                : menuService.getMenuList();
        Set<Long> scopedIds = getErpScopedMenuIds(allMenus);
        Set<Long> menuIds = getExplicitRoleMenuIds(roles, scopedIds, allMenus);
        boolean superAdmin = roleService.hasAnySuperAdmin(convertSet(roles, RoleDO::getId));
        allMenus.stream().filter(menu -> !scopedIds.contains(menu.getId()))
                .filter(menu -> superAdmin || (tenantAdmin && TenantAdminBusinessPolicy.isBusinessMenu(menu)))
                .map(MenuDO::getId).forEach(menuIds::add);
        // 同时收敛历史角色授权，避免套餐已撤销的菜单通过旧授权再次出现。
        if (tenantAdmin) menuIds.retainAll(convertSet(allMenus, MenuDO::getId));
        return menuIds;
    }

    private Set<Long> getErpScopedMenuIds(List<MenuDO> allMenus) {
        // 永久与临时角色共用同一 ERP 目录及权限边界。
        Set<Long> scopedIds = new HashSet<>(ErpDataPermission.PAGE_IDS);
        boolean changed;
        do {
            changed = false;
            for (MenuDO menu : allMenus) {
                if (scopedIds.contains(menu.getParentId())
                        || ErpDataPermission.requiresExplicitGrant(menu.getPermission())) {
                    changed |= scopedIds.add(menu.getId());
                }
            }
        } while (changed);
        return scopedIds;
    }

    private Set<Long> getExplicitRoleMenuIds(List<RoleDO> roles, Set<Long> scopedIds, List<MenuDO> allMenus) {
        Set<Long> executiveIds = convertSet(roles, RoleDO::getId, role -> EXECUTIVE_VIEWER.equals(role.getCode()));
        Set<Long> dashboardIds = executiveIds.isEmpty() ? Set.of() : convertSet(allMenus, MenuDO::getId,
                menu -> REGISTRATION_DASHBOARD.equals(menu.getPermission())
                        || DOCUMENT_DASHBOARD.equals(menu.getPermission()));
        Set<Long> legacyRoleIds = roles.stream().filter(role -> ErpDataPermission.LEGACY_ROLES.contains(role.getCode()))
                .map(RoleDO::getId).collect(java.util.stream.Collectors.toSet());
        return roleMenuMapper.selectListByRoleId(convertSet(roles, RoleDO::getId)).stream()
                .filter(grant -> !executiveIds.contains(grant.getRoleId()) || dashboardIds.contains(grant.getMenuId()))
                .filter(grant -> !scopedIds.contains(grant.getMenuId()) || !legacyRoleIds.contains(grant.getRoleId()))
                .map(RoleMenuDO::getMenuId).collect(java.util.stream.Collectors.toCollection(HashSet::new));
    }

    @Override
    public Set<Long> getCommonMenuListByUserId(Long userId) {
        return convertSet(commonMenuService.effective(userId), MenuDO::getId);
    }

    @Override
    public Set<Long> getDynamicMenuListByUserId(Long userId) {
        return systemEntitlementService.getActiveMenuIdsByUserId(userId);
    }

    @Override
    @Cacheable(value = RedisKeyConstants.MENU_ROLE_ID_LIST, key = "#menuId")
    public Set<Long> getMenuRoleIdListByMenuIdFromCache(Long menuId) {
        return convertSet(roleMenuMapper.selectListByMenuId(menuId), RoleMenuDO::getRoleId);
    }

    // ========== 用户-角色的相关方法  ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = RedisKeyConstants.USER_ROLE_ID_LIST, key = "#userId")
    public void assignUserRole(Long userId, Set<Long> roleIds, String reason, String idempotencyKey) {
        assignUserRole(userId, roleIds, null, reason, idempotencyKey);
    }

    private static final String REGISTRATION_MANAGER = "dcc_registration_certificate_approver";
    private static final String EXECUTIVE_VIEWER = "dcc_executive_viewer";
    static final Set<String> REGISTRATION_TYPES = Set.of("DOMESTIC", "CE", "FDA");

    @Override
    public Map<Long, Set<String>> getRegistrationScopes() {
        RoleDO manager = roleService.getRoleByCode(REGISTRATION_MANAGER);
        if (manager == null) return Map.of();
        return userRoleMapper.selectListByRoleIds(List.of(manager.getId())).stream()
                .collect(Collectors.toMap(UserRoleDO::getUserId, row -> registrationTypes(row.getRegistrationTypes())));
    }

    private static Set<String> registrationTypes(String stored) {
        return stored == null ? Set.of() : Set.of(stored.split(","));
    }

    private Map<String, Object> assignmentState(Long userId, Set<Long> roleIds, Set<String> types) {
        Map<String, Object> state = new LinkedHashMap<>(permissionSetState("userId", userId, "roleIds", roleIds));
        if (types != null) state.put("registrationTypes", types.stream().sorted().toList());
        return state;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = RedisKeyConstants.USER_ROLE_ID_LIST, key = "#userId")
    public void assignUserRole(Long userId, Set<Long> roleIds, Set<String> types, String reason, String idempotencyKey) {
        requirePermissionCommandEvidence(reason, idempotencyKey);
        if (types != null && (types.isEmpty() || types.stream().anyMatch(t -> t == null || !REGISTRATION_TYPES.contains(t)))) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0(400, "请选择有效的注册证类型");
        }
        var command = permissionCommandProtocol.begin("system.permission.user-role.assign", userId,
                reason, idempotencyKey, assignmentState(userId, roleIds, types));
        applyUserRole(command, userId, roleIds, false, types);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = RedisKeyConstants.USER_ROLE_ID_LIST, key = "#userId")
    public void initializeTenantAdministrator(Long tenantId, Long userId, Long roleId, String reason, String idempotencyKey) {
        requireTenantAdministration(tenantId, "system:tenant:create");
        var command = permissionCommandProtocol.beginTenantAdministration("system.permission.user-role.assign", userId,
                reason, idempotencyKey, permissionSetState("userId", userId, "roleIds", Set.of(roleId)),
                tenantId, "system:tenant:create");
        if (command.replayed()) return;
        if (adminUserMapper.selectPermissionSubjectForUpdate(tenantId, userId) == null) {
            throw new IllegalStateException("Permission user subject not found in tenant");
        }
        approvalAuthority.lockTenantApprovalAuthority(tenantId);
        TenantDO tenant = tenantMapper.selectById(tenantId);
        RoleDO role = roleMapper.selectPermissionSubjectForUpdate(tenantId, roleId);
        if (tenant == null || !Objects.equals(userId, tenant.getContactUserId()) || role == null
                || !RoleCodeEnum.TENANT_ADMIN.getCode().equals(role.getCode())
                || !Objects.equals(RoleTypeEnum.SYSTEM.getType(), role.getType())) {
            throw new IllegalStateException("Tenant administrator initialization subject mismatch");
        }
        applyUserRole(command, userId, Set.of(roleId), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = RedisKeyConstants.USER_ROLE_ID_LIST, key = "#userId")
    // 平台操作人不属于目标部门。仅在克隆初始化时排除部门过滤，仍按目标租户和用户加锁并校验授权。
    @DataPermission(excludeRules = DeptDataPermissionRule.class)
    public void initializeClonedUserRoles(Long tenantId, Long userId, Set<Long> roleIds, String reason, String idempotencyKey) {
        requireTenantAdministration(tenantId, "system:tenant:update");
        requirePermanentCloneAdministrator();
        var command = permissionCommandProtocol.beginTenantAdministration("system.permission.user-role.assign", userId,
                reason, idempotencyKey, permissionSetState("userId", userId, "roleIds", roleIds),
                tenantId, "system:tenant:update");
        if (command.replayed()) return;
        AdminUserDO user = adminUserMapper.selectPermissionSubjectForUpdate(tenantId, userId);
        if (user == null || !CommonStatusEnum.DISABLE.getStatus().equals(user.getStatus())
                || !"RESET_REQUIRED".equals(user.getPasswordCredentialStatus())
                || !userRoleMapper.selectPermissionRowsForUpdate(tenantId, userId).isEmpty()) {
            throw new IllegalStateException("克隆授权仅限尚未分配角色的停用新账号");
        }
        for (Long id : roleIds) {
            if (RoleCodeEnum.isAdminRole(requirePermissionRole(tenantId, id).getCode())) {
                throw new IllegalStateException("不能通过克隆授予管理员角色");
            }
        }
        applyUserRole(command, userId, roleIds, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = RedisKeyConstants.USER_ROLE_ID_LIST, key = "#userId")
    @DataPermission(excludeRules = DeptDataPermissionRule.class)
    public void initializeContactBusinessRoles(Long tenantId, Long userId, Set<Long> businessRoles, String reason, String key) {
        requireTenantAdministration(tenantId, "system:tenant:create");
        requireTenantAdministration(tenantId, "system:tenant:update");
        requirePermanentCloneAdministrator();
        TenantDO tenant = tenantMapper.selectById(tenantId);
        if (tenant == null || !Objects.equals(userId, tenant.getContactUserId()) || businessRoles.isEmpty()) {
            throw new IllegalStateException("仅限新租户联系人初始化业务角色");
        }
        for (Long id : businessRoles) {
            if (RoleCodeEnum.isAdminRole(requirePermissionRole(tenantId, id).getCode())) {
                throw new IllegalStateException("不能通过克隆追加管理员角色");
            }
        }
        var current = userRoleMapper.selectPermissionRowsForUpdate(tenantId, userId);
        if (current.size() != 1 || !RoleCodeEnum.TENANT_ADMIN.getCode().equals(
                requirePermissionRole(tenantId, current.get(0).getRoleId()).getCode())) {
            throw new IllegalStateException("租户联系人不是初始管理员");
        }
        Set<Long> merged = new java.util.TreeSet<>(businessRoles);
        merged.add(current.get(0).getRoleId());
        var command = permissionCommandProtocol.beginTenantAdministration("system.permission.user-role.assign", userId,
                reason, key, permissionSetState("userId", userId, "roleIds", merged), tenantId, "system:tenant:update");
        applyUserRole(command, userId, merged, false);
    }

    private void requirePermanentCloneAdministrator() {
        var actor = SecurityFrameworkUtils.getLoginUser();
        TenantUtils.execute(actor.getTenantId(), () -> {
            // hasAnyRoles also accepts temporary grants. A cross-tenant clone requires a permanent assignment.
            RoleDO admin = roleMapper.selectOne(new LambdaQueryWrapperX<RoleDO>()
                    .eq(RoleDO::getTenantId, actor.getTenantId()).eq(RoleDO::getCode, RoleCodeEnum.SUPER_ADMIN.getCode())
                    .eq(RoleDO::getStatus, CommonStatusEnum.ENABLE.getStatus()));
            if (admin == null || userRoleMapper.selectCount(new LambdaQueryWrapperX<UserRoleDO>()
                    .eq(UserRoleDO::getTenantId, actor.getTenantId()).eq(UserRoleDO::getUserId, actor.getId())
                    .eq(UserRoleDO::getRoleId, admin.getId())) == 0) {
                throw new org.springframework.security.access.AccessDeniedException("仅平台超级管理员可克隆用户授权");
            }
        });
    }

    private void requireTenantAdministration(Long tenantId, String permission) {
        if (!Set.of("system:tenant:create", "system:tenant:update", "system:tenant-package:update").contains(permission)
                || !Objects.equals(tenantId, TenantContextHolder.getRequiredTenantId())) {
            throw new IllegalStateException("Tenant administration target or action mismatch");
        }
        var actor = SecurityFrameworkUtils.getLoginUser();
        if (actor == null || actor.getId() == null || actor.getTenantId() == null) {
            throw new IllegalStateException("Authenticated tenant administrator required");
        }
        TenantUtils.execute(actor.getTenantId(), () -> {
            TenantDO platform = tenantMapper.selectById(actor.getTenantId());
            if (platform == null || !Objects.equals(platform.getPackageId(), TenantDO.PACKAGE_ID_SYSTEM)
                    || !hasAnyPermissions(actor.getId(), permission)) {
                throw new IllegalStateException("Tenant administration permission denied");
            }
        });
    }

    private void applyUserRole(PermissionCommandProtocol.Command command, Long userId, Set<Long> roleIds,
                               boolean initializeAdministrator) {
        applyUserRole(command, userId, roleIds, initializeAdministrator, null);
    }

    private void applyUserRole(PermissionCommandProtocol.Command command, Long userId, Set<Long> roleIds,
                               boolean initializeAdministrator, Set<String> types) {
        if (command.replayed()) return;
        if (adminUserMapper.selectPermissionSubjectForUpdate(command.tenantId(), userId) == null) {
            throw new IllegalStateException("Permission user subject not found in tenant");
        }
        var authority = approvalAuthority.lockTenantApprovalAuthority(command.tenantId());
        // 获得角色拥有角色编号
        var rows = userRoleMapper.selectPermissionRowsForUpdate(command.tenantId(), userId);
        Set<Long> dbRoleIds = convertSet(rows, UserRoleDO::getRoleId);
        RoleDO manager = roleService.getRoleByCode(REGISTRATION_MANAGER);
        Long managerId = manager == null ? null : manager.getId();
        boolean assigned = managerId != null && roleIds != null && roleIds.contains(managerId);
        UserRoleDO existing = rows.stream().filter(row -> row.getRoleId().equals(managerId)).findFirst().orElse(null);
        // Editing another role must not replace a manager's scope with a stale client copy.
        Set<String> beforeTypes = existing == null ? null : registrationTypes(existing.getRegistrationTypes());
        boolean preserveScope = assigned && existing != null && types == null && !dbRoleIds.equals(roleIds);
        if (!preserveScope && assigned != (types != null)) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0(400,
                    assigned ? "分配注册部经理必须选择注册证类型" : "仅注册部经理可配置注册证类型");
        }
        String scope = preserveScope ? existing.getRegistrationTypes()
                : assigned ? String.join(",", new TreeSet<>(types)) : null;
        if (initializeAdministrator) {
            if (!dbRoleIds.isEmpty()) throw new IllegalStateException("Tenant administrator already initialized");
        } else {
            validateAssignableUserRoles(dbRoleIds, roleIds);
        }
        Set<Long> beforeRoleIds = sortedLongSet(dbRoleIds);
        // 计算新增和删除的角色编号
        Set<Long> roleIdList = CollUtil.emptyIfNull(roleIds);
        Collection<Long> createRoleIds = CollUtil.subtract(roleIdList, dbRoleIds);
        Collection<Long> deleteMenuIds = CollUtil.subtract(dbRoleIds, roleIdList);
        // 执行新增和删除。对于已经授权的角色，不用做任何处理
        if (!CollectionUtil.isEmpty(createRoleIds)) {
            userRoleMapper.insertBatch(CollectionUtils.convertList(createRoleIds, roleId -> {
                UserRoleDO entity = new UserRoleDO();
                entity.setUserId(userId);
                entity.setRoleId(roleId);
                if (roleId.equals(managerId)) entity.setRegistrationTypes(scope);
                entity.setTenantId(command.tenantId());
                return entity;
            }));
        }
        if (!CollectionUtil.isEmpty(deleteMenuIds)) {
            userRoleMapper.deleteListByUserIdAndRoleIdIds(userId, deleteMenuIds);
        }
        if (types != null && existing != null && !types.equals(beforeTypes)) {
            existing.setRegistrationTypes(scope);
            if (userRoleMapper.updateById(existing) != 1) throw new IllegalStateException("注册证审批范围保存失败");
        }
        var saved = userRoleMapper.selectPermissionRowsForUpdate(command.tenantId(), userId);
        var persisted = convertSet(saved, UserRoleDO::getRoleId);
        if (assigned && saved.stream().noneMatch(row -> managerId.equals(row.getRoleId())
                && Objects.equals(scope, row.getRegistrationTypes()))) throw new IllegalStateException("注册证审批范围核对失败");
        approvalAuthority.incrementLockedAuthorityRevision(command.tenantId(), authority.revision());
        permissionCommandProtocol.finish(command,
                assignmentState(userId, beforeRoleIds, beforeTypes),
                assignmentState(userId, persisted, preserveScope ? beforeTypes : types));
    }

    private void validateAssignableUserRoles(Collection<Long> currentRoleIds, Collection<Long> targetRoleIds) {
        if (CollectionUtil.isEmpty(targetRoleIds)) {
            return;
        }
        if (hasAnyRestrictedRole(currentRoleIds)) {
            return;
        }
        if (hasAnyRestrictedRole(targetRoleIds)) {
            throw exception(USER_ASSIGN_HIGH_PERMISSION_FORBIDDEN);
        }
    }

    private boolean hasAnyRestrictedRole(Collection<Long> roleIds) {
        if (CollectionUtil.isEmpty(roleIds)) {
            return false;
        }
        List<RoleDO> roles = new ArrayList<>(roleService.getRoleListFromCache(roleIds));
        roles.removeIf(role -> !CommonStatusEnum.ENABLE.getStatus().equals(role.getStatus()));
        if (CollUtil.isEmpty(roles)) {
            return false;
        }
        for (RoleDO role : roles) {
            if (role != null && RoleCodeEnum.isAdminRole(role.getCode())) {
                return true;
            }
        }

        List<RoleMenuDO> roleMenus = roleMenuMapper.selectListByRoleId(roleIds);
        Set<Long> menuIds = convertSet(roleMenus, RoleMenuDO::getMenuId);
        if (CollUtil.isEmpty(menuIds)) {
            return false;
        }
        List<MenuDO> menus = menuService.getMenuList(menuIds);
        Set<Long> auditorRoleIds = convertSet(roles, RoleDO::getId,
                role -> role != null && EDHR_AUDITOR_ROLE_CODE.equals(role.getCode()));
        Set<Long> projectCodeAdminRoleIds = convertSet(roles, RoleDO::getId,
                role -> role != null && "dcc_project_code_admin".equals(role.getCode()));
        for (MenuDO menu : menus) {
            if (menu == null || !isLogPermission(menu.getPermission())) {
                continue;
            }
            // 业务日志例外逐角色核对，不能通过混合角色放行其他日志授权。
            if (roleMenus.stream().anyMatch(grant -> Objects.equals(grant.getMenuId(), menu.getId())
                    && !(auditorRoleIds.contains(grant.getRoleId()) && menu.getPermission().endsWith(":query"))
                    && !(projectCodeAdminRoleIds.contains(grant.getRoleId())
                        && "dcc:controlled-file:log:query".equals(menu.getPermission())))) {
                return true;
            }
        }
        return false;
    }

    private boolean isLogPermission(String permission) {
        return permission != null && LOG_PERMISSION_PATTERN.matcher(permission).find();
    }

    @Override
    @CacheEvict(value = RedisKeyConstants.USER_ROLE_ID_LIST, key = "#userId")
    public void processUserDeleted(Long userId) {
        userRoleMapper.deleteListByUserId(userId);
        userRoleMapper.deleteUserExclusions(TenantContextHolder.getRequiredTenantId(), userId);
    }

    @Override
    public RoleTargets getRoleTargets(Long roleId) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        RoleDO role = roleMapper.selectOne(new LambdaQueryWrapperX<RoleDO>()
                .eq(RoleDO::getTenantId, tenant).eq(RoleDO::getId, roleId));
        if (role == null) throw exception(ROLE_NOT_EXISTS);
        return new RoleTargets(userRoleMapper.departmentIds(tenant, roleId),
                visibleUsers(tenant, getDirectUserIds(Set.of(roleId))),
                visibleUsers(tenant, userRoleMapper.excludedIds(tenant, roleId)), canAssignDepartments(role));
    }

    private Set<Long> visibleUsers(Long tenant, Set<Long> ids) {
        return ids.isEmpty() ? Set.of() : convertSet(adminUserMapper.selectList(
                new LambdaQueryWrapperX<AdminUserDO>().select(AdminUserDO::getId)
                        .eq(AdminUserDO::getTenantId, tenant).in(AdminUserDO::getId, ids)), AdminUserDO::getId);
    }

    private boolean canAssignDepartments(RoleDO role) {
        return CommonStatusEnum.isEnable(role.getStatus()) && !REGISTRATION_MANAGER.equals(role.getCode())
                && !EXECUTIVE_VIEWER.equals(role.getCode())
                && !RoleCodeEnum.isAdminRole(role.getCode()) && !hasAnyRestrictedRole(Set.of(role.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignRoleDepartments(Long roleId, Set<Long> expectedDeptIds, Set<Long> deptIds,
                               Set<Long> expectedExcludedUserIds, Set<Long> excludedUserIds,
                                      String reason, String idempotencyKey) {
        requirePermissionCommandEvidence(reason, idempotencyKey);
        Objects.requireNonNull(deptIds);
        Objects.requireNonNull(expectedDeptIds);
        var requested = new LinkedHashMap<>(departmentState(roleId, deptIds, Objects.requireNonNull(excludedUserIds)));
        requested.put("expectedExcludedUserIds", PermissionCommandProtocol.ids(Objects.requireNonNull(expectedExcludedUserIds)));
        requested.put("expectedDeptIds", PermissionCommandProtocol.ids(expectedDeptIds));
        var command = permissionCommandProtocol.begin("system.permission.role-department.assign", roleId,
                reason, idempotencyKey, requested);
        if (command.replayed()) return;
        Long tenant = command.tenantId();
        var authority = approvalAuthority.lockTenantApprovalAuthority(tenant);
        RoleDO role = requirePermissionRole(tenant, roleId);
        Set<Long> before = userRoleMapper.departmentIds(tenant, roleId);
        Set<Long> previous = userRoleMapper.excludedIds(tenant, roleId);
        if (!before.equals(expectedDeptIds) || !visibleUsers(tenant, previous).equals(expectedExcludedUserIds)) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0(409,
                    "部门授权已变化，请重新打开后核对");
        }
        Set<Long> added = new HashSet<>(deptIds);
        added.removeAll(before);
        if (!added.isEmpty()) {
            if (!canAssignDepartments(role)) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0(400,
                        "停用角色、高权限角色、注册部经理和集团管理层不能按部门授权");
            }
            // The simple tree contains every department. Validate the full branch under the actor's data scope.
            Set<Long> branch = new HashSet<>(added);
            var tree = deptService.getSimpleDeptList();
            boolean changed;
            do {
                changed = false;
                for (var dept : tree) {
                    if (branch.contains(dept.getParentId())) changed |= branch.add(dept.getId());
                }
            } while (changed);
            deptService.validateDeptList(branch);
        }
        userRoleMapper.clearDepartments(tenant, roleId);
        if (!deptIds.isEmpty()) userRoleMapper.insertDepartments(tenant, roleId, deptIds);
        Set<Long> saved = userRoleMapper.departmentIds(tenant, roleId);
        if (!saved.equals(deptIds)) throw new IllegalStateException("角色部门授权保存失败");
        Set<Long> newlyExcluded = new HashSet<>(excludedUserIds);
        newlyExcluded.removeAll(previous);
        if (!newlyExcluded.isEmpty() && (!visibleUsers(tenant, newlyExcluded).equals(newlyExcluded)
                || !convertSet(userRoleMapper.departmentMembers(tenant, Set.of(roleId), newlyExcluded),
                        UserRoleDO::getUserId).equals(newlyExcluded))) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0(409,
                    "排除人员不在当前授权部门内，请重新打开后核对");
        }
        // Retain exclusions outside the operator's data scope, including after personnel transfers.
        Set<Long> next = new HashSet<>(previous);
        next.removeAll(expectedExcludedUserIds);
        next.addAll(excludedUserIds);
        if (!previous.equals(next)) {
            userRoleMapper.clearExclusions(tenant, roleId);
            if (!next.isEmpty()) userRoleMapper.insertExclusions(tenant, roleId, next);
            if (!next.equals(userRoleMapper.excludedIds(tenant, roleId))) throw new IllegalStateException("排除人员保存失败");
        }
        approvalAuthority.incrementLockedAuthorityRevision(tenant, authority.revision());
        permissionCommandProtocol.finish(command, departmentState(roleId, before, previous),
                departmentState(roleId, saved, next));
    }

    private Map<String, Object> departmentState(Long roleId, Set<Long> departments, Set<Long> excluded) {
        return Map.of("roleId", roleId.toString(), "deptIds", PermissionCommandProtocol.ids(departments),
                "excludedUserIds", PermissionCommandProtocol.ids(excluded));
    }

    @Override
    public Set<Long> getDirectRoleIds(Long userId) {
        return convertSet(userRoleMapper.selectListByUserId(userId), UserRoleDO::getRoleId);
    }

    @Override
    public Set<Long> getDirectUserIds(Collection<Long> roleIds) {
        return convertSet(userRoleMapper.selectListByRoleIds(roleIds), UserRoleDO::getUserId);
    }

    @Override
    public Set<Long> getUserRoleIdListByUserId(Long userId) {
        Set<Long> ids = new LinkedHashSet<>(getDirectRoleIds(userId));
        userRoleMapper.departmentMembers(TenantContextHolder.getRequiredTenantId(), null, Set.of(userId))
                .forEach(grant -> ids.add(grant.getRoleId()));
        return ids;
    }

    @Override
    public Set<Long> getUserRoleIdListByUserIdFromCache(Long userId) {
        // A cached union would keep granting roles after a transfer or a department revocation.
        return getUserRoleIdListByUserId(userId);
    }

    @Override
    public Set<Long> getUserRoleIdListByRoleId(Collection<Long> roleIds) {
        if (CollUtil.isEmpty(roleIds)) return Set.of();
        Set<Long> ids = new LinkedHashSet<>(getDirectUserIds(roleIds));
        userRoleMapper.departmentMembers(TenantContextHolder.getRequiredTenantId(), roleIds, null)
                .forEach(grant -> ids.add(grant.getUserId()));
        return ids;
    }

    /**
     * 获得用户拥有的角色，并且这些角色是开启状态的
     *
     * @param userId 用户编号
     * @return 用户拥有的角色
     */
    @VisibleForTesting
    List<RoleDO> getEnableUserRoleListByUserIdFromCache(Long userId) {
        List<RoleDO> roles = getEnablePermanentRoleListByUserIdFromCache(userId);
        roles.addAll(getEnableTemporaryRoleListByUserId(userId));
        return roles;
    }

    private List<RoleDO> getEnablePermanentRoleListByUserIdFromCache(Long userId) {
        // 获得用户拥有的角色编号
        Set<Long> roleIds = new LinkedHashSet<>(getSelf().getUserRoleIdListByUserIdFromCache(userId));
        // 获得角色数组，并移除被禁用的
        List<RoleDO> roles = new ArrayList<>(roleService.getRoleListFromCache(roleIds));
        roles.removeIf(role -> !CommonStatusEnum.ENABLE.getStatus().equals(role.getStatus()));
        return roles;
    }

    @Override
    public Set<Long> getTemporaryMenuListByUserId(Long userId) {
        var roles=getEnableTemporaryRoleListByUserId(userId).stream()
                .filter(role->Objects.equals(role.getTenantId(),
                        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId())).toList();
        if (roles.isEmpty()) return Set.of();
        // 临时管理员不自动补齐菜单，旧角色也不能恢复 ERP 目录或按钮。
        List<MenuDO> allMenus = menuService.getMenuList();
        return getExplicitRoleMenuIds(roles, getErpScopedMenuIds(allMenus), allMenus);
    }

    private List<RoleDO> getEnableTemporaryRoleListByUserId(Long userId) {
        Set<Long> temporaryRoleIds = temporaryRoleGrantService.getActiveRoleIdsByUserId(userId, LocalDateTime.now());
        if (CollUtil.isEmpty(temporaryRoleIds)) {
            return new ArrayList<>();
        }
        List<RoleDO> temporaryRoles = new ArrayList<>(roleService.getRoleListFromCache(temporaryRoleIds));
        temporaryRoles.removeIf(role -> !CommonStatusEnum.ENABLE.getStatus().equals(role.getStatus()));
        return temporaryRoles;
    }

    // ========== 用户-部门的相关方法  ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignRoleDataScope(Long roleId, Integer dataScope, Set<Long> dataScopeDeptIds,
                                    String reason, String idempotencyKey) {
        requirePermissionCommandEvidence(reason, idempotencyKey);
        Map<String, Object> requested = new LinkedHashMap<>();
        requested.put("roleId", String.valueOf(roleId));
        requested.put("dataScope", dataScope);
        requested.put("dataScopeDeptIds", PermissionCommandProtocol.ids(dataScopeDeptIds));
        var command = permissionCommandProtocol.begin("system.permission.role-data-scope.assign", roleId,
                reason, idempotencyKey, requested);
        if (command.replayed()) return;
        approvalAuthority.lockTenantApprovalAuthority(command.tenantId());
        RoleDO beforeRole = requirePermissionRole(command.tenantId(), roleId);
        Map<String, Object> beforeState = roleDataScopeState(beforeRole);
        roleService.updateRoleDataScope(roleId, dataScope, dataScopeDeptIds);
        permissionCommandProtocol.finish(command, beforeState,
                roleDataScopeState(requirePermissionRole(command.tenantId(), roleId)));
    }

    @Override
    @DataPermission(enable = false) // 关闭数据权限，不然就会出现递归获取数据权限的问题
    public DeptDataPermissionRespDTO getDeptDataPermission(Long userId) {
        // 获得用户的角色
        List<RoleDO> roles = getEnableUserRoleListByUserIdFromCache(userId);

        // 如果角色为空，则只能查看自己
        DeptDataPermissionRespDTO result = new DeptDataPermissionRespDTO();
        if (CollUtil.isEmpty(roles)) {
            result.setSelf(true);
            return result;
        }

        // 获得用户的部门编号的缓存，通过 Guava 的 Suppliers 惰性求值，即有且仅有第一次发起 DB 的查询
        Supplier<Long> userDeptId = Suppliers.memoize(() -> userService.getUser(userId).getDeptId());
        // 遍历每个角色，计算
        for (RoleDO role : roles) {
            // 为空时，跳过
            if (role.getDataScope() == null) {
                continue;
            }
            // 情况一，ALL
            if (Objects.equals(role.getDataScope(), DataScopeEnum.ALL.getScope())) {
                result.setAll(true);
                continue;
            }
            // 情况二，DEPT_CUSTOM
            if (Objects.equals(role.getDataScope(), DataScopeEnum.DEPT_CUSTOM.getScope())) {
                CollUtil.addAll(result.getDeptIds(), role.getDataScopeDeptIds());
                // 自定义范围严格使用角色配置；查看本人须通过 SELF 角色组合明确授权。
                continue;
            }
            // 情况三，DEPT_ONLY
            if (Objects.equals(role.getDataScope(), DataScopeEnum.DEPT_ONLY.getScope())) {
                CollectionUtils.addIfNotNull(result.getDeptIds(), userDeptId.get());
                continue;
            }
            // 情况四，DEPT_DEPT_AND_CHILD
            if (Objects.equals(role.getDataScope(), DataScopeEnum.DEPT_AND_CHILD.getScope())) {
                Long deptId = userDeptId.get();
                // 用户未设置部门，直接跳过；否则 getChildDeptIdListFromCache 走缓存注解会因 null key 报错
                if (deptId == null) {
                    continue;
                }
                CollUtil.addAll(result.getDeptIds(), deptService.getChildDeptIdListFromCache(deptId));
                // 添加本身部门编号
                result.getDeptIds().add(deptId);
                continue;
            }
            // 情况五，SELF
            if (Objects.equals(role.getDataScope(), DataScopeEnum.SELF.getScope())) {
                result.setSelf(true);
                continue;
            }
            // 未知情况，error log 即可
            log.error("[getDeptDataPermission][LoginUser({}) role({}) 无法处理]", userId, toJsonString(result));
        }
        return result;
    }

    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     *
     * @return 自己
     */
    private PermissionServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

    private void requirePermissionCommandEvidence(String reason, String idempotencyKey) {
        PermissionCommandProtocol.validateKey(idempotencyKey);
        if (StrUtil.hasBlank(reason, idempotencyKey)) {
            throw new IllegalArgumentException("Permission change reason and idempotencyKey are required");
        }
    }

    private RoleDO requirePermissionRole(Long tenantId, Long roleId) {
        RoleDO role = roleMapper.selectPermissionSubjectForUpdate(tenantId, roleId);
        if (role == null) throw new IllegalStateException("Permission role subject not found in tenant");
        return role;
    }

    private Map<String, Object> permissionSetState(String subjectField, Long id, String setField, Collection<Long> values) {
        return Map.of(subjectField, String.valueOf(id), setField, PermissionCommandProtocol.ids(values));
    }

    private Map<String, Object> roleDataScopeState(RoleDO role) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("roleId", role.getId().toString());
        state.put("dataScope", role.getDataScope());
        state.put("dataScopeDeptIds", PermissionCommandProtocol.ids(role.getDataScopeDeptIds()));
        return state;
    }

    private Set<Long> sortedLongSet(Collection<Long> values) {
        return values == null ? Set.of() : new TreeSet<>(values);
    }

}
