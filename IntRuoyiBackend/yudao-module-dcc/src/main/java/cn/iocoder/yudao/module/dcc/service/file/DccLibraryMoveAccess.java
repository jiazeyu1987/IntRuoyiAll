package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 迁移角色的内部编码因租户而异。只认本租户文控 2.0 分类下启用的角色，包含部门分配。 */
@Service
@RequiredArgsConstructor
public class DccLibraryMoveAccess {
    private final PermissionApi permissions;
    private final AdminUserApi users;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    private Set<String> roles(Long actor) {
        if (actor == null || TenantContextHolder.isIgnore()
                || !DccAccessUserIdentity.isEnabledTenantUser(actor, users.getUser(actor))) return Set.of();
        var ids = permissions.getUserRoleIdListByUserId(actor);
        if (ids.isEmpty()) return Set.of();
        return new HashSet<>(new NamedParameterJdbcTemplate(jdbc).queryForList("""
                SELECT TRIM(r.name) FROM system_role r
                JOIN system_role_category c ON c.id=r.category_id AND c.tenant_id=r.tenant_id
                WHERE r.tenant_id=:tenant AND r.id IN (:ids) AND r.deleted=0 AND r.status=0
                  AND c.deleted=0 AND c.status=0 AND REPLACE(c.name,' ','')='文控2.0'
                """, Map.of("tenant", TenantContextHolder.getRequiredTenantId(), "ids", ids), String.class));
    }

    private boolean controller(Set<String> roles) {
        return roles.contains("文控") || roles.contains("文控（文控2.0迁移）");
    }

    public boolean isController(Long actor) {
        return controller(roles(actor));
    }

    public Set<String> scopes(Long actor) {
        var roles = roles(actor);
        if (!controller(roles)) return Set.of();
        Set<String> scopes = new HashSet<>();
        if (permissions.hasAnyPermissions(actor, "dcc:controlled-file:archive:query")) scopes.add("ARCHIVE");
        if ((roles.contains("QMS文件夹编辑（原授权）") || roles.contains("QMS文件夹编辑"))
                && permissions.hasAnyPermissions(actor, "dcc:library:qms:edit")) scopes.add("QMS");
        if ((roles.contains("通用文件夹编辑（原授权）") || roles.contains("通用文件夹编辑"))
                && permissions.hasAnyPermissions(actor, "dcc:library:general:edit")) scopes.add("GENERAL");
        return Set.copyOf(scopes);
    }

    public void require(Long actor, String from, String to) {
        var allowed = scopes(actor);
        if (!allowed.contains(from) || !allowed.contains(to))
            throw new ServiceException(403, "请核对文控 2.0 中的「文控」角色及其权限。涉及 QMS 或通用文件夹还需对应的文件夹编辑角色。");
    }
}
