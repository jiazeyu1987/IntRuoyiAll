package cn.iocoder.yudao.module.crm.framework.permission.core.aop;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmPermissionDO;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.util.CrmPermissionUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import java.util.*;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
/** Shared policy used by enforced detail reads and response link capabilities. */
@Component
public class CrmPermissionEvaluator {
    @Resource private AdminUserApi adminUserApi;
    /** A response-local context; never cached across users or requests. */
    public final class ReadContext {
        private Boolean admin;
        private Set<Long> subordinateIds;
        private boolean isAdmin() {
            if (admin == null) admin = CrmPermissionUtils.isCrmAdmin();
            return admin;
        }
        private Set<Long> subordinateIds() {
            if (subordinateIds == null) {
                subordinateIds = convertSet(adminUserApi.getUserListBySubordinate(getUserId()), AdminUserRespDTO::getId);
            }
            return subordinateIds;
        }
    }

    public ReadContext newReadContext() { return new ReadContext(); }

    public boolean hasPermission(List<CrmPermissionDO> bizPermissions, Integer permissionLevel) {
        return hasPermission(bizPermissions, permissionLevel, newReadContext());
    }

    public boolean hasPermission(List<CrmPermissionDO> bizPermissions, Integer permissionLevel, ReadContext context) {
        // 1. 如果是超级管理员则直接通过
        if (context.isAdmin()) {
            return true;
        }
        // 特殊：没有数据权限的情况，针对 READ 的特殊处理
        if (CollUtil.isEmpty(bizPermissions)) {
            // 1.1 公海数据，如果没有团队成员，大家也应该有 READ 权限才对
            if (CrmPermissionLevelEnum.isRead(permissionLevel)) {
                return true;
            }
            // 没有数据权限的情况下超出了读权限直接报错，避免后面校验空指针
            return false;
        } else { // 1.2 有数据权限但是没有负责人的情况
            if (!anyMatch(bizPermissions, item -> CrmPermissionLevelEnum.isOwner(item.getLevel()))
                && CrmPermissionLevelEnum.isRead(permissionLevel)) {
                return true;
            }
        }

        // 2. 只考虑自的身权限
        Long userId = getUserId();
        CrmPermissionDO userPermission = CollUtil.findOne(bizPermissions, permission -> ObjUtil.equal(permission.getUserId(), userId));
        if (userPermission != null) {
            if (isUserPermissionValid(userPermission, permissionLevel)) {
                return true;
            }
        }

        // 3. 考虑下级的权限
        for (Long subordinateUserId : context.subordinateIds()) {
            CrmPermissionDO subordinatePermission = CollUtil.findOne(bizPermissions,
                    permission -> ObjUtil.equal(permission.getUserId(), subordinateUserId));
            if (subordinatePermission != null && isUserPermissionValid(subordinatePermission, permissionLevel)) {
                return true;
            }
        }

        // 4. 没有权限，由调用方决定显示文本或拒绝访问
        return false;
    }

    /**
     * 校验用户权限是否有效
     *
     * @param userPermission   用户拥有的权限
     * @param permissionLevel  需要的权限级别
     * @return 是否有效
     */
    @SuppressWarnings("RedundantIfStatement")
    private boolean isUserPermissionValid(CrmPermissionDO userPermission, Integer permissionLevel) {
        // 2.1 情况一：如果自己是负责人，则默认有所有权限
        if (CrmPermissionLevelEnum.isOwner(userPermission.getLevel())) {
            return true;
        }
        // 2.2 情况二：校验自己是否有读权限
        if (CrmPermissionLevelEnum.isRead(permissionLevel)) {
            if (CrmPermissionLevelEnum.isRead(userPermission.getLevel()) // 校验当前用户是否有读权限
                    || CrmPermissionLevelEnum.isWrite(userPermission.getLevel())) { // 校验当前用户是否有写权限
                return true;
            }
        }
        // 2.3 情况三：校验自己是否有写权限
        if (CrmPermissionLevelEnum.isWrite(permissionLevel)) {
            if (CrmPermissionLevelEnum.isWrite(userPermission.getLevel())) { // 校验当前用户是否有写权限
                return true;
            }
        }
        return false;
    }


    private static Long getUserId() { return WebFrameworkUtils.getLoginUserId(); }
}
