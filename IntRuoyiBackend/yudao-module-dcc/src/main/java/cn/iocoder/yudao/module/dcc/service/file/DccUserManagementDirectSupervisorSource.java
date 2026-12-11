package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;

import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.Set;

/** The initiating group's configured leader is always the first reviewer, including self-review. */
@Service
public class DccUserManagementDirectSupervisorSource implements DccDirectSupervisorSource {
    /** A truthful domain outcome that public callers may expose separately from technical directory failures. */
    public static final class RelationUnavailableException extends IllegalStateException {
        private final String reasonCode;

        private RelationUnavailableException(String reasonCode, String message) {
            super(reasonCode + "：" + message);
            this.reasonCode = reasonCode;
        }

        public String getReasonCode() {
            return reasonCode;
        }

        public ServiceException toServiceException() {
            return new ServiceException(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants
                    .DIRECT_SUPERVISOR_SOURCE_UNAVAILABLE.getCode(), getMessage());
        }
    }

    @Resource
    private AdminUserApi adminUserApi;

    @Resource
    private DeptApi deptApi;

    @Override
    public Evidence require(Context context) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (TenantContextHolder.isIgnore() || context == null
                || !Objects.equals(tenantId, context.tenantId())
                || context.requesterId() == null || context.requesterId() <= 0
                || !Set.of("UPLOAD", "REVISION", "OBSOLETE").contains(
                        context.applicationType() == null ? "" : context.applicationType())) {
            throw new IllegalArgumentException("DIRECT_SUPERVISOR_CONTEXT_INVALID：所属部门主管来源租户或申请人身份无效");
        }
        var requester=adminUserApi.getUser(context.requesterId());
        requireEnabledAccount(requester, context.requesterId(), tenantId, "DEPARTMENT_SUPERVISOR_REQUESTER_INVALID");
        if(requester.getDeptId()==null || requester.getDeptId()<=0)
            throw new RelationUnavailableException("DEPARTMENT_SUPERVISOR_DEPARTMENT_MISSING", "发起人未配置所属部门");
        var department=deptApi.getDept(requester.getDeptId());
        if(department==null || !Objects.equals(department.getId(),requester.getDeptId())
                || !CommonStatusEnum.ENABLE.getStatus().equals(department.getStatus()))
            throw new RelationUnavailableException("DEPARTMENT_SUPERVISOR_DEPARTMENT_INVALID", "发起人所属部门不存在或已停用");
        Long supervisorId=department.getLeaderUserId();
        if(supervisorId==null || supervisorId<=0)
            throw new RelationUnavailableException("DEPARTMENT_SUPERVISOR_NOT_CONFIGURED", "请在所属部门的编辑页面配置部门主管");
        requireEnabledAccount(adminUserApi.getUser(supervisorId),supervisorId,tenantId,"DEPARTMENT_SUPERVISOR_ACCOUNT_INVALID");
        String facts=cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Arrays.asList(
                tenantId,context.requesterId(),requester.getDeptId(),department.getStatus(),supervisorId));
        return new Evidence(tenantId,context.requesterId(),supervisorId,"SYSTEM_DEPARTMENT_LEADER",
                "SYSTEM_DEPARTMENT_LEADER:"+tenantId+":"+requester.getDeptId(),cn.hutool.crypto.digest.DigestUtil.sha256Hex(facts));
    }

    private void requireEnabledAccount(AdminUserRespDTO account, Long userId, Long tenantId, String errorCode) {
        if (account == null || !Objects.equals(account.getId(), userId)
                || !Objects.equals(account.getTenantId(), tenantId)
                || !CommonStatusEnum.ENABLE.getStatus().equals(account.getStatus())) {
            throw new RelationUnavailableException(errorCode, "账号不存在、停用或不属于当前租户");
        }
    }
}
