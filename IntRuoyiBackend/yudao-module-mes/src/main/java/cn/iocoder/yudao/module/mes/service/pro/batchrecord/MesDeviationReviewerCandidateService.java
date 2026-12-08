package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesDeviationReviewerRespVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesDeviationReviewerCandidateMapper;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import java.util.Objects;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MesDeviationReviewerCandidateService {
    @Resource private MesDeviationReviewerCandidateMapper candidateMapper;
    @Resource private PermissionApi permissions;

    // Node responsibilities can span departments; the explicit tenant predicate remains mandatory.
    @DataPermission(enable = false)
    public List<MesDeviationReviewerRespVO> list(String node) {
        String nodePermission = MesProEdhrDeviationReviewTaskService.permission(node);
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var users = candidateMapper.selectEnabledByTenant(tenantId).stream()
                .filter(user -> user.getId() != null && Objects.equals(tenantId, user.getTenantId())
                        && CommonStatusEnum.isEnable(user.getStatus())).toList();
        var eligibleIds = permissions.getUserIdsWithAllPermissions(users.stream().map(user -> user.getId()).toList(),
                "mes:pro-edhr-work-task:query", nodePermission);
        return users.stream()
                .filter(user -> eligibleIds.contains(user.getId()))
                .map(user -> {
                    var result = new MesDeviationReviewerRespVO();
                    result.setId(user.getId());
                    result.setUsername(user.getUsername());
                    result.setNickname(user.getNickname());
                    return result;
                }).toList();
    }
}
