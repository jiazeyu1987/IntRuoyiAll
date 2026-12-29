package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.PostDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.dept.PostService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import org.springframework.stereotype.Component;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Personnel values are sampled only while creating a new signature. */
@Component
public class MesBatchRecordSignatureActorSnapshot {
    private final DeptService deptService;
    private final PostService postService;
    private final PermissionService permissionService;
    private final RoleService roleService;
    public MesBatchRecordSignatureActorSnapshot(DeptService deptService, PostService postService,
            PermissionService permissionService, RoleService roleService) {
        this.deptService = deptService;
        this.postService = postService;
        this.permissionService = permissionService;
        this.roleService = roleService;
    }

    PersonnelSnapshot capture(AdminUserDO user) {
        String deptName = resolveDeptName(user.getDeptId());
        String postNames = resolvePostNames(user);
        String roleNames = resolveRoleNames(user.getId());
        return new PersonnelSnapshot(user.getUsername(), user.getDeptId(), deptName, postNames, roleNames,
                StrUtil.hasBlank(deptName, postNames, roleNames) ? "CAPTURED_PARTIAL_ORG" : "CAPTURED");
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

    record PersonnelSnapshot(String actorUsernameSnapshot, Long actorDeptIdSnapshot,
            String actorDeptNameSnapshot, String actorPostNamesSnapshot, String actorRoleNamesSnapshot,
            String snapshotStatus) {}
}
