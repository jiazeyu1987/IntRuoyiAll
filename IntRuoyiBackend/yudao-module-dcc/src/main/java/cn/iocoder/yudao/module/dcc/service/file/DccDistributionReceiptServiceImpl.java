package cn.iocoder.yudao.module.dcc.service.file;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileDistributionRecipientAckReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileDistributionRecipientSignReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDistributionDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDistributionRecipientDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileDistributionMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileDistributionRecipientMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.*;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_NOT_EXISTS;

@Service
@Validated
public class DccDistributionReceiptServiceImpl implements DccDistributionReceiptService {
    private static final Set<String> RECEIPT_FILE_STATUSES = Set.of("ACTIVE", "SUPERSEDED", "OBSOLETE");
    private static final Set<String> RECEIPT_DISTRIBUTION_STATUSES = Set.of("PENDING", "SENT", "READ", "ACKNOWLEDGED");
    @Resource private DccControlledFileMapper controlledFileMapper;
    @Resource private DccControlledFileDistributionMapper distributionMapper;
    @Resource private DccControlledFileDistributionRecipientMapper distributionRecipientMapper;
    @Resource private DccSignatureVerificationService signatureVerificationService;
    @Resource private DccControlledFileSignatureBindingService signatureBindingService;
    @Resource private GxpAuditService gxpAuditService;
    @Resource private cn.iocoder.yudao.module.system.api.user.AdminUserApi adminUserApi;
    @Resource private cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMessageJobMapper messageJobMapper;
    @Resource private DccControlledFileMessageDeliveryService messageDeliveryService;
    @Resource private cn.iocoder.yudao.module.system.api.dept.DeptApi deptApi;

    @Override
    public java.util.List<cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccWorkflowDistributionRecipientRespVO> getAssignableRecipients(
            Long userId, Long controlledFileId, Long distributionId, Long recipientId) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var file = controlledFileMapper.selectById(controlledFileId);
        var scope = distributionMapper.selectById(distributionId);
        var leader = distributionRecipientMapper.selectById(recipientId);
        if (TenantContextHolder.isIgnore() || file == null || scope == null || leader == null
                || !Objects.equals(file.getTenantId(), tenant) || !Objects.equals(scope.getControlledFileId(), controlledFileId)
                || file.getControlledTime() == null || file.getActivatedTime() == null || file.getDistributedTime() == null
                || !RECEIPT_FILE_STATUSES.contains(file.getStatus()) || !"PUBLIC_FOLDER".equals(scope.getDistributionMedium())
                || !RECEIPT_DISTRIBUTION_STATUSES.contains(scope.getStatus())
                || !Objects.equals(leader.getDistributionId(), distributionId) || !Objects.equals(leader.getUserId(), userId)
                || !"DEPARTMENT_LEADER".equals(leader.getRecipientRole()) || leader.getReadAt() == null)
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        // This exact receipt task authorizes its department directory; menu data scope does not.
        // Tenant filtering remains enabled, and the current department leader is checked below.
        var dept = DataPermissionUtils.executeIgnore(() -> deptApi.getDept(scope.getDepartmentId()));
        if (dept == null || !Integer.valueOf(0).equals(dept.getStatus()) || !Objects.equals(dept.getLeaderUserId(), userId))
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        Map<Long, cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO> assignableDepartments =
                resolveAssignableDepartments(scope.getDepartmentId(), dept);
        var job = leader.getMessageJobId() == null ? null : messageJobMapper.selectById(leader.getMessageJobId());
        if (job == null || !"SENT".equals(job.getStatus()) || job.getSentAt() == null
                || !Objects.equals(job.getBusinessId(), distributionId) || !Objects.equals(job.getRecipientUserId(), userId))
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        var users = DataPermissionUtils.executeIgnore(() -> adminUserApi.getUserListByDeptIds(assignableDepartments.keySet()));
        if (users == null || users.stream().anyMatch(Objects::isNull)) throw new IllegalStateException("部门签收人目录缺失或包含空记录");
        return users.stream().filter(user -> assignableDepartments.containsKey(user.getDeptId())
                && Objects.equals(user.getTenantId(), tenant) && Integer.valueOf(0).equals(user.getStatus()))
                .map(user -> new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccWorkflowDistributionRecipientRespVO(
                        user.getId(), user.getNickname(), assignableDepartments.get(user.getDeptId()).getName()))
                .toList();
    }

    private Map<Long, cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO> resolveAssignableDepartments(
            Long rootDepartmentId, cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO root) {
        Map<Long, cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO> all = new LinkedHashMap<>();
        all.put(rootDepartmentId, root);
        var children = DataPermissionUtils.executeIgnore(() -> deptApi.getChildDeptList(rootDepartmentId));
        if (children == null || children.stream().anyMatch(Objects::isNull))
            throw new IllegalStateException("签收负责人部门层级读取失败");
        for (var child : children) {
            if (child.getId() == null || child.getParentId() == null || all.putIfAbsent(child.getId(), child) != null)
                throw new IllegalStateException("签收负责人部门层级数据无效");
        }
        Map<Long, cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO> enabled = new LinkedHashMap<>();
        enabled.put(rootDepartmentId, root);
        boolean changed;
        do {
            changed = false;
            for (var child : children) {
                if (!enabled.containsKey(child.getId()) && Integer.valueOf(0).equals(child.getStatus())
                        && enabled.containsKey(child.getParentId())) {
                    enabled.put(child.getId(), child);
                    changed = true;
                }
            }
        } while (changed);
        if (enabled.size() != 1 + children.stream().filter(child -> Integer.valueOf(0).equals(child.getStatus())
                && hasEnabledAncestor(child, enabled, all)).count())
            throw new IllegalStateException("签收负责人部门层级不完整");
        return enabled;
    }

    private boolean hasEnabledAncestor(cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO child,
            Map<Long, cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO> enabled,
            Map<Long, cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO> all) {
        var parent = all.get(child.getParentId());
        return parent != null && enabled.containsKey(parent.getId());
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    @GxpWriteOperation(operationId="dcc.distribution.recipient.body-opened")
    public void recordDistributionBodyOpened(Long userId,Long controlledFileId,Long distributionId,Long recipientId) {
        Long tenant=TenantContextHolder.getRequiredTenantId();
        if(userId==null || controlledFileId==null || distributionId==null || recipientId==null)
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        var login=cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUser();
        var currentUser=adminUserApi.getUser(userId);
        if(TenantContextHolder.isIgnore() || login==null || !Objects.equals(login.getId(),userId) || !Objects.equals(login.getTenantId(),tenant) || !Objects.equals(login.getUserType(),2)
                || currentUser==null || !Objects.equals(currentUser.getId(),userId) || !Objects.equals(currentUser.getTenantId(),tenant)
                || !Integer.valueOf(0).equals(currentUser.getStatus()))throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        var file=controlledFileMapper.selectByIdAndTenantForUpdate(tenant,controlledFileId);
        if(file==null)throw exception(CONTROLLED_FILE_NOT_EXISTS);
        var scope=distributionMapper.selectByIdAndTenantForUpdate(tenant,distributionId);
        var recipient=distributionRecipientMapper.selectByIdAndTenantForUpdate(tenant,recipientId);
        if(!Objects.equals(file.getTenantId(),tenant) || file.getControlledTime()==null || file.getActivatedTime()==null || file.getDistributedTime()==null
                || !RECEIPT_FILE_STATUSES.contains(file.getStatus()) || scope==null || !Objects.equals(scope.getControlledFileId(),controlledFileId)
                || !"PUBLIC_FOLDER".equals(scope.getDistributionMedium()) || !RECEIPT_DISTRIBUTION_STATUSES.contains(scope.getStatus())
                || recipient==null || !Objects.equals(recipient.getDistributionId(),distributionId) || !Objects.equals(recipient.getUserId(),userId))
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        var job=recipient.getMessageJobId()==null?null:messageJobMapper.selectByIdAndTenantForUpdate(tenant,recipient.getMessageJobId());
        if(job==null || !"SENT".equals(job.getStatus()) || job.getSentAt()==null || !"DISTRIBUTION".equals(job.getBusinessType())
                || !Objects.equals(job.getBusinessId(),distributionId) || !Objects.equals(job.getRecipientUserId(),userId))
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        if(recipient.getReadAt()!=null)return;
        var openedAt=LocalDateTime.now().withNano(0);
        if(distributionRecipientMapper.updateById(DccControlledFileDistributionRecipientDO.builder().id(recipientId).readAt(openedAt).build())!=1)
            throw new IllegalStateException("真实正文打开事实未持久化");
        var before=new java.util.TreeMap<String,Object>();before.put("controlledFileId",controlledFileId);before.put("versionNo",file.getVersionNo());
        before.put("distributionId",distributionId);before.put("recipientId",recipientId);before.put("userId",userId);before.put("readAt",null);
        var after=new java.util.TreeMap<String,Object>(before);after.put("readAt",openedAt);
        // Keep the real authenticated recipient context; automatic SYSTEM_ACTOR helper is intentionally not used.
        gxpAuditService.append(GxpAuditCommand.builder().operationId("dcc.distribution.recipient.body-opened")
                .subjectId("DCC_DISTRIBUTION_RECIPIENT:"+tenant+":"+recipientId).subjectVersion(file.getVersionNo())
                .reason("已授权并成功读取本次精确下发版本正文")
                .beforeState(GxpAuditStateEnvelope.builder().state("UNOPENED").objectVersion(file.getVersionNo()).canonicalJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(before)).build())
                .afterState(GxpAuditStateEnvelope.builder().state("BODY_OPENED").objectVersion(file.getVersionNo()).canonicalJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(after)).build())
                .idempotencyKey("DCC_BODY_OPEN:"+tenant+":"+recipientId).source("DccDistributionReceiptServiceImpl.recordDistributionBodyOpened").build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void acknowledgeElectronicDistribution(Long userId, Long controlledFileId, Long distributionId,
            Long recipientId, DccControlledFileDistributionRecipientAckReqVO request) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (userId == null || controlledFileId == null || distributionId == null || recipientId == null)
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        // Serialize all recipients beneath the same exact version; aggregate with current locking reads.
        DccControlledFileDO file = controlledFileMapper.selectByIdAndTenantForUpdate(tenantId, controlledFileId);
        if (file == null) throw exception(CONTROLLED_FILE_NOT_EXISTS);
        if (!Objects.equals(file.getTenantId(), tenantId) || !RECEIPT_FILE_STATUSES.contains(file.getStatus())
                || file.getControlledTime() == null || file.getActivatedTime() == null || file.getDistributedTime() == null)
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        DccControlledFileDistributionDO distribution = distributionMapper.selectByIdAndTenantForUpdate(tenantId, distributionId);
        if (distribution == null || !Objects.equals(controlledFileId, distribution.getControlledFileId())
                || !"PUBLIC_FOLDER".equals(distribution.getDistributionMedium())
                || !RECEIPT_DISTRIBUTION_STATUSES.contains(distribution.getStatus()))
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        DccControlledFileDistributionRecipientDO recipient = distributionRecipientMapper.selectByIdAndTenantForUpdate(tenantId, recipientId);
        if (recipient == null || !Objects.equals(distributionId, recipient.getDistributionId())
                || !Objects.equals(userId, recipient.getUserId()) || !"SIGNER".equals(recipient.getRecipientRole())
                || recipient.getReadAt() == null)
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        if (recipient.getAcknowledgedAt() != null)
            throw exception(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_DISTRIBUTION_ALREADY_ACKNOWLEDGED);
        if (request == null || StrUtil.isBlank(request.getPassword())
                || request.getComment() != null && request.getComment().length() > 1000)
            throw new IllegalArgumentException("签收密码必填，可选意见不得超过1000字");
        String comment = request.getComment() == null ? null : request.getComment().trim();
        DccUnifiedSignatureResult signature = signatureVerificationService.verifyPasswordAndCreateSignature(
                userId, controlledFileId, "DISTRIBUTION:" + distributionId + ":" + recipientId,
                "DISTRIBUTION", "DISTRIBUTION_ACK", request.getPassword(), comment);
        if (signature == null || signature.getSignatureId() == null || signature.getSignedAt() == null
                || !Objects.equals(controlledFileId, signature.getControlledFileId())
                || !Objects.equals(file.getVersionNo(), signature.getVersionNo()))
            throw new IllegalStateException("签收缺少本次精确文件版本的正式签名证据");
        signatureBindingService.bindElectronicReceipt(file, signature.getSignatureId(), userId, distributionId, recipientId);
        LocalDateTime acknowledgedAt = signature.getSignedAt();
        // Opening is a separate fact. A signature must never fabricate readAt.
        if (distributionRecipientMapper.updateById(DccControlledFileDistributionRecipientDO.builder()
                .id(recipientId).acknowledgedAt(acknowledgedAt).ackComment(comment).build()) != 1)
            throw new IllegalStateException("签收回执未持久化");
        var recipients = distributionRecipientMapper.selectListByDistributionIdForUpdate(tenantId, distributionId);
        if (recipients == null || recipients.isEmpty() || recipients.stream().anyMatch(Objects::isNull)
                || recipients.stream().noneMatch(row -> Objects.equals(row.getId(), recipientId)))
            throw new IllegalStateException("签收汇总缺少正式收件名单");
        var signers = recipients.stream().filter(row -> "SIGNER".equals(row.getRecipientRole())).toList();
        if (signers.isEmpty()) throw new IllegalStateException("本部门尚未形成指定签收名单");
        boolean complete = signers.stream().allMatch(row -> row.getAcknowledgedAt() != null);
        if (complete) {
            LocalDateTime completedAt = recipients.stream().map(DccControlledFileDistributionRecipientDO::getAcknowledgedAt)
                    .filter(Objects::nonNull).max(LocalDateTime::compareTo).filter(time -> time.isAfter(acknowledgedAt))
                    .orElse(acknowledgedAt);
            if (distributionMapper.updateById(DccControlledFileDistributionDO.builder().id(distributionId)
                    .status("ACKNOWLEDGED").acknowledgedBy(userId).acknowledgedAt(completedAt).build()) != 1)
                throw new IllegalStateException("下发签收完成状态未持久化");
        }
    }

    @Override
    @GxpWriteOperation(operationId="dcc.distribution.recipient.assign-signers")
    @Transactional(rollbackFor = Exception.class)
    public void createDistributionRecipientSign(Long userId, Long controlledFileId, Long distributionId,
            Long recipientId, DccControlledFileDistributionRecipientSignReqVO request) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var login = cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUser();
        var file = controlledFileMapper.selectByIdAndTenantForUpdate(tenant, controlledFileId);
        var scope = distributionMapper.selectByIdAndTenantForUpdate(tenant, distributionId);
        var leader = distributionRecipientMapper.selectByIdAndTenantForUpdate(tenant, recipientId);
        if (request == null || request.getUserIds() == null || request.getUserIds().isEmpty()
                || request.getUserIds().stream().anyMatch(Objects::isNull)
                || request.getUserIds().stream().distinct().count() != request.getUserIds().size()
                || TenantContextHolder.isIgnore() || login == null || !Objects.equals(login.getId(), userId)
                || !Objects.equals(login.getTenantId(), tenant) || file == null || scope == null || leader == null
                || !Objects.equals(file.getTenantId(), tenant) || file.getControlledTime() == null || file.getActivatedTime() == null
                || file.getDistributedTime() == null || !RECEIPT_FILE_STATUSES.contains(file.getStatus())
                || !Objects.equals(scope.getControlledFileId(), controlledFileId) || !"PUBLIC_FOLDER".equals(scope.getDistributionMedium())
                || !RECEIPT_DISTRIBUTION_STATUSES.contains(scope.getStatus()) || !Objects.equals(leader.getDistributionId(), distributionId)
                || !Objects.equals(leader.getUserId(), userId) || !"DEPARTMENT_LEADER".equals(leader.getRecipientRole())
                || leader.getReadAt() == null)
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        var dept = DataPermissionUtils.executeIgnore(() -> deptApi.getDept(scope.getDepartmentId()));
        if (dept == null || !Integer.valueOf(0).equals(dept.getStatus()) || !Objects.equals(dept.getLeaderUserId(), userId))
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        Map<Long, cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO> assignableDepartments =
                resolveAssignableDepartments(scope.getDepartmentId(), dept);
        var leaderJob = leader.getMessageJobId() == null ? null : messageJobMapper.selectByIdAndTenantForUpdate(tenant, leader.getMessageJobId());
        if (leaderJob == null || !"SENT".equals(leaderJob.getStatus()) || leaderJob.getSentAt() == null
                || !Objects.equals(leaderJob.getBusinessId(), distributionId) || !Objects.equals(leaderJob.getRecipientUserId(), userId))
            throw exception(CONTROLLED_FILE_DISTRIBUTION_RECEIPT_NOT_ALLOWED);
        var users = DataPermissionUtils.executeIgnore(() -> adminUserApi.getUserList(request.getUserIds()));
        if (users == null || users.size() != request.getUserIds().size() || users.stream().anyMatch(user -> user == null
                || !Objects.equals(user.getTenantId(), tenant) || !assignableDepartments.containsKey(user.getDeptId())
                || !Integer.valueOf(0).equals(user.getStatus()) || !request.getUserIds().contains(user.getId())))
            throw new IllegalArgumentException("指定签收人必须是本部门或下属部门内的当前启用人员");
        var existing = distributionRecipientMapper.selectListByDistributionIdForUpdate(tenant, distributionId);
        if (existing == null) throw new IllegalStateException("下发接收人名单读取失败");
        if (existing.stream().anyMatch(row -> row != null && "SIGNER".equals(row.getRecipientRole())))
            throw new IllegalArgumentException("本部门签收人已指定，不能重复指定");
        for (Long signerId : request.getUserIds()) {
            var signer = DccControlledFileDistributionRecipientDO.builder().tenantId(tenant).distributionId(distributionId)
                    .userId(signerId).recipientRole("SIGNER").designatedByUserId(userId).designatedAt(LocalDateTime.now().withNano(0)).build();
            if (distributionRecipientMapper.insert(signer) != 1 || signer.getId() == null) throw new IllegalStateException("指定签收义务未保存");
            var job = cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMessageJobDO.builder().tenantId(tenant)
                    .businessType("DISTRIBUTION").businessId(distributionId).recipientUserId(signerId)
                    .templateCode("dcc_distribution").status("PENDING").build();
            if (messageJobMapper.insert(job) != 1 || job.getId() == null
                    || distributionRecipientMapper.updateById(DccControlledFileDistributionRecipientDO.builder()
                        .id(signer.getId()).messageJobId(job.getId()).build()) != 1) throw new IllegalStateException("指定签收通知任务未保存");
            messageDeliveryService.dispatchMessageJob(job, java.util.Map.of());
        }
    }
}
