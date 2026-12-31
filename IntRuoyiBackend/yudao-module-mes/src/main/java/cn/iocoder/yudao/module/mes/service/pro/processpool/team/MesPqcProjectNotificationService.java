package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.enums.DccProjectCodeStatusConstants;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesPqcProjectNotificationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesPqcProjectNotificationMapper.Binding;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesPqcProjectNotificationMapper.Inspector;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserIdempotentReqDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
@RequiredArgsConstructor
public class MesPqcProjectNotificationService {
    private static final DateTimeFormatter SUBMIT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final DccProjectCodeMapper projectMapper;
    private final MesPqcProjectNotificationMapper mapper;
    private final NotifyMessageSendApi notifications;

    public record Project(Long projectId, String projectCode, String projectName, List<Long> userIds) {}
    public record Settings(List<Inspector> inspectors, List<Project> projects) {}

    // PQC 组员可以跨部门。候选人只按租户、登录组长、在岗关系和正式角色确定。
    @DataPermission(enable = false)
    public Settings settings(Long leaderId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var assigned = mapper.selectBindings(tenantId, leaderId).stream()
                .collect(Collectors.groupingBy(Binding::projectId, Collectors.mapping(Binding::userId, Collectors.toList())));
        var projects = projectMapper.selectEnabledList().stream()
                .map(p -> new Project(p.getId(), p.getProjectCode(), p.getProjectName(),
                        assigned.getOrDefault(p.getId(), List.of())))
                .toList();
        return new Settings(mapper.selectInspectors(tenantId, leaderId), projects);
    }

    @DataPermission(enable = false)
    @Transactional(rollbackFor = Exception.class)
    public void replace(Long leaderId, Long projectId, List<Long> userIds) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        // 锁定项目后再替换，避免两个窗口同时首次配置时合并成意料之外的名单。
        var project = projectMapper.selectByIdForUpdate(projectId);
        if (project == null || !tenantId.equals(project.getTenantId()) || !"PROJECT".equals(project.getLibraryScope())
                || !DccProjectCodeStatusConstants.ENABLE.equals(project.getStatus())) {
            throw invalidParamException("项目不存在或已停用，请刷新项目列表");
        }
        var recipients = userIds.stream().distinct().toList();
        if (!recipients.isEmpty()) {
            var eligible = mapper.selectInspectors(tenantId, leaderId).stream().map(Inspector::userId).collect(Collectors.toSet());
            if (!eligible.containsAll(recipients)) {
                throw invalidParamException("只能选择本组已启用且具有 PQC 权限的检验员，请刷新后重选");
            }
        }
        mapper.clearProject(tenantId, leaderId, projectId);
        if (!recipients.isEmpty() && mapper.insertRecipients(tenantId, leaderId, projectId, recipients) != recipients.size()) {
            throw new IllegalStateException("PQC 项目通知接收人保存不完整");
        }
    }

    // 报工设备账号的数据范围不能过滤检验员。由提交后回调在独立通知事务中调用。
    @DataPermission(enable = false)
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void notifyFirstReport(Long activeOrderId, Long eventId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var report = mapper.selectFirstReport(tenantId, activeOrderId, eventId);
        if (report == null) return;
        var recipients = mapper.selectRecipients(tenantId, report.projectId());
        if (recipients.isEmpty()) return;

        if (report.reporterName() == null || report.reporterName().isBlank()
                || report.processName() == null || report.processName().isBlank()
                || report.submittedAt() == null || report.productionQuantity() == null) {
            throw new IllegalStateException("PQC 通知缺少正式报工人、工序、提交时间或生产数量，报工事件 " + eventId);
        }
        String batchInfo = report.batchCode() == null || report.batchCode().isBlank()
                ? "" : " · 批号 " + report.batchCode();
        Map<String, Object> params = Map.of(
                "workOrderCode", report.workOrderCode(), "projectCode", report.projectCode(), "batchInfo", batchInfo,
                "reporterName", report.reporterName(), "processName", report.processName(),
                "submittedAt", SUBMIT_TIME.format(report.submittedAt()),
                "productionQuantity", report.productionQuantity().stripTrailingZeros().toPlainString());
        for (Long userId : recipients) {
            var request = new NotifySendSingleToUserIdempotentReqDTO();
            request.setUserId(userId);
            request.setTemplateCode("MES_PQC_PROJECT_REPORTED");
            request.setTemplateParams(params);
            request.setBusinessKey("mes:pqc:reported:" + tenantId + ":" + activeOrderId + ":" + userId);
            Long messageId = notifications.sendSingleMessageIdempotentlyToAdmin(request);
            if (messageId == null || messageId <= 0) {
                throw new IllegalStateException("PQC 项目报工通知未取得站内信回执");
            }
        }
    }
}
