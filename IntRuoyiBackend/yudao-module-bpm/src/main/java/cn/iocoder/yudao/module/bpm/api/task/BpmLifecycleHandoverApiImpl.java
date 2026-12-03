package cn.iocoder.yudao.module.bpm.api.task;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmLifecycleHandoverRecordReqDTO;
import cn.iocoder.yudao.module.bpm.dal.mysql.task.BpmSupervisorHandoverMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Set;

@Service
@DataPermission(enable = false)
@Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
public class BpmLifecycleHandoverApiImpl implements BpmLifecycleHandoverApi {
    @Resource private BpmSupervisorHandoverMapper mapper;
    @Resource private AdminUserApi users;
    @Resource private Validator validator;

    @Override
    public void validateAndLock(Long previousUserId, Long recipientId, String documentType, String documentNo) {
        require(previousUserId != null && previousUserId > 0 && recipientId != null && recipientId > 0
                && !Objects.equals(previousUserId, recipientId), "请选择不同于原处理人的有效接收人");
        require(documentType != null && Set.of("RESIGNATION", "TRANSFER").contains(documentType)
                && StrUtil.isNotBlank(documentNo) && documentNo.length() <= 64, "必须关联已登记的离职或转岗单据");
        Long tenant = TenantContextHolder.getRequiredTenantId();
        // Deterministic account order avoids opposite-direction personnel transfers locking each other.
        for (Long id : java.util.stream.Stream.of(previousUserId, recipientId).sorted().toList()) {
            var user = users.lockSignatureIdentity(id);
            require(user != null && StrUtil.isNotBlank(user.getNickname()), "交接人员不存在或姓名缺失");
            if (Objects.equals(id, recipientId)) require(Integer.valueOf(0).equals(user.getStatus()), "接收人已停用");
        }
        var previous = mapper.lockAccount(tenant, previousUserId);
        require(previous != null && Objects.equals(previous.getDocumentType(), documentType)
                && Objects.equals(previous.getDocumentNo(), documentNo), "原处理人的离职/转岗单据已变化或未登记，请刷新后重试");
    }

    @Override
    public void record(BpmLifecycleHandoverRecordReqDTO request) {
        require(request != null && validator.validate(request).isEmpty(), "人员交接记录缺少有效的任务、人员或单据信息");
        require(Objects.equals(SecurityFrameworkUtils.getLoginUserId(), request.getActorId()), "交接操作人与当前登录人不一致");
        validateAndLock(request.getPreviousUserId(), request.getRecipientId(), request.getDocumentType(), request.getDocumentNo());
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var previous = mapper.lockAccount(tenant, request.getPreviousUserId());
        var recipient = users.getUser(request.getRecipientId());
        require(recipient != null, "接收人不存在");
        require(mapper.recordDomain(tenant, request, previous.getNickname(), recipient.getNickname()) == 1,
                "人员交接记录未保存");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new ServiceException(1_009_002_080, message);
    }
}
