package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import java.util.Objects;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.*;

/** Import is a separate function; category EDIT rules define its scope without granting file editing. */
@Component
public class DccControlledFileImportPermissionSupport {
    @Resource private PermissionApi permissions;
    @Resource private AdminUserApi users;
    @Resource private DccProjectCodeMapper projects;
    @Resource private DccProjectAccessService projectAccess;
    @Resource private DccControlledFileCategoryPermissionSupport categoryAccess;

    public void requireImporter(Long actor) {
        if (!DccAccessUserIdentity.isEnabledTenantUser(actor, actor == null ? null : users.getUser(actor))
                || !permissions.hasAnyPermissions(actor, "dcc:controlled-file:import"))
            throw exception(CONTROLLED_IMPORT_PERMISSION_REQUIRED);
    }

    public DccProjectCodeDO requireEditableProject(Long actor, Long projectId) {
        requireImporter(actor);
        var project = projectId == null ? null : projects.selectById(projectId);
        if (project == null || !Objects.equals(project.getTenantId(), TenantContextHolder.getRequiredTenantId())
                || !"ENABLE".equals(project.getStatus()))
            throw exception(CONTROLLED_IMPORT_PROJECT_UNAVAILABLE);
        if (!projectAccess.hasProjectEditorOrOwner(actor, projectId))
            throw exception(CONTROLLED_IMPORT_PROJECT_EDIT_REQUIRED);
        return project;
    }

    public void assertProjectCategory(Long actor, Long projectId, Long categoryId) {
        var project = requireEditableProject(actor, projectId);
        if (!project.isLibrary() && !categoryAccess.controlledImportCategoryIds(actor).contains(categoryId))
            throw exception(CONTROLLED_IMPORT_CATEGORY_EDIT_REQUIRED);
    }
}
