package cn.iocoder.yudao.module.system.service.permission;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.controller.admin.permission.vo.menu.MenuListReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.TenantCommonMenuMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class TenantCommonMenuService {
    @Resource private TenantCommonMenuMapper mapper;
    @Resource private MenuService menuService;
    @Resource private PermissionCommandProtocol protocol;
    @Resource private ApprovalAuthorityApi authority;

    public List<MenuDO> effective(Long userId) {
        var tenant = TenantContextHolder.getTenantId();
        var actor = SecurityFrameworkUtils.getLoginUser();
        if (tenant == null || userId == null || actor == null
                || !Objects.equals(actor.getUserType(), UserTypeEnum.ADMIN.getValue())
                || !Objects.equals(actor.getTenantId(), tenant)) return List.of();
        return mapper.effective(tenant, userId).stream()
                .filter(m -> !PlatformConfigurationAccess.isPlatformPermission(m.getPermission())).toList();
    }

    public Set<Long> configured() {
        return mapper.configured(TenantContextHolder.getRequiredTenantId());
    }

    public List<MenuDO> choices() {
        var menus = menuService.getMenuListByTenant(new MenuListReqVO().setStatus(0)).stream()
                .filter(m -> !PlatformConfigurationAccess.isPlatformPermission(m.getPermission())).toList();
        return menuService.filterDisableMenus(menus);
    }

    @Transactional(rollbackFor = Exception.class)
    public void assign(Set<Long> ids, String reason, String key) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var after = state(tenant, ids);
        var cmd = protocol.begin("system.permission.tenant-common-menu.assign", tenant, reason, key, after);
        if (cmd.replayed()) return;
        var revision = authority.lockTenantApprovalAuthority(tenant);
        var allowed = choices().stream().map(MenuDO::getId).collect(java.util.stream.Collectors.toSet());
        if (!allowed.containsAll(ids)) throw new IllegalArgumentException("通用权限包含未启用、超出套餐或仅限平台配置的菜单");
        var before = configured();
        if (mapper.clear(tenant) != before.size() || (!ids.isEmpty() && mapper.insertMenus(tenant, ids) != ids.size()))
            throw new IllegalStateException("租户通用权限写入数量不一致");
        authority.incrementLockedAuthorityRevision(tenant, revision.revision());
        protocol.finish(cmd, state(tenant, before), after);
    }

    private static Map<String,Object> state(Long tenant, Set<Long> ids) {
        return Map.of("tenantId", tenant.toString(), "menuIds", PermissionCommandProtocol.ids(ids));
    }
}
