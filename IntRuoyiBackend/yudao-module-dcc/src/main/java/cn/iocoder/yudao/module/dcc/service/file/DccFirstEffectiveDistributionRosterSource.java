package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Resolves the first effective dispatch to each selected department's configured leader. */
@Service
public class DccFirstEffectiveDistributionRosterSource implements DccDistributionRosterSource {
    private final DeptService deptService;
    private final AdminUserApi adminUserApi;

    public DccFirstEffectiveDistributionRosterSource(DeptService deptService, AdminUserApi adminUserApi) {
        this.deptService = deptService;
        this.adminUserApi = adminUserApi;
    }

    @Override
    public Resolution resolve(Request request) {
        if (request == null || TenantContextHolder.isIgnore()
                || !Objects.equals(request.tenantId(), TenantContextHolder.getTenantId())
                || !positive(request.tenantId()) || !positive(request.batchId()) || !positive(request.sourceEventId())
                || !positive(request.masterId()) || !positive(request.controlledFileId())
                || !text(request.eventKey()) || !text(request.versionNo()) || !text(request.approvalProcessInstanceId())
                || request.activatedAt() == null || request.activatedAt().isAfter(LocalDateTime.now()))
            return new NotReady("ROSTER_REQUEST_INVALID", "首次生效下发缺少当前租户、精确版本或生效事件身份");
        if (request.savedDepartmentIds() == null || request.savedDepartmentIds().isEmpty())
            return new NotReady("ROSTER_DEPARTMENTS_MISSING", "本版本没有保存下发部门，不能生成空名单成功");
        var ids = new TreeSet<Long>();
        for (String value : request.savedDepartmentIds()) {
            if (value == null || !value.matches("[1-9][0-9]{0,18}"))
                return new NotReady("ROSTER_REQUEST_INVALID", "保存下发部门身份无效：" + value);
            final long id;
            try { id = Long.parseLong(value); }
            catch (NumberFormatException invalid) { return new NotReady("ROSTER_REQUEST_INVALID", "保存下发部门身份超出 Long 范围：" + value); }
            if (!ids.add(id)) return new NotReady("ROSTER_REQUEST_INVALID", "保存下发部门身份重复：" + value);
        }
        // Only these internal directory reads ignore the actor's department data permission. Tenant filtering remains enabled.
        return DataPermissionUtils.executeIgnore(() -> readDirectory(request, List.copyOf(ids)));
    }

    private Resolution readDirectory(Request request, List<Long> departmentIds) {
        var unavailable = new ArrayList<Long>();
        var departments = new TreeMap<Long, DeptDO>();
        for (Long id : departmentIds) {
            var department = deptService.getDept(id);
            if (department == null || !Objects.equals(id, department.getId())
                    || !Objects.equals(0, department.getStatus())
                    || department.getLeaderUserId() == null || department.getLeaderUserId() <= 0) unavailable.add(id);
            else departments.put(id, department);
        }
        if (!unavailable.isEmpty())
            return new NotReady("ROSTER_DEPARTMENT_LEADER_MISSING", "下发部门不存在、停用或未配置部门负责人：" + unavailable);
        var leaderIds = departments.values().stream().map(DeptDO::getLeaderUserId).distinct().toList();
        var users = adminUserApi.getUserList(leaderIds);
        if (users == null) throw new IllegalStateException("系统目录未返回下发部门负责人读取结果：" + leaderIds);
        var byId = new HashMap<Long, cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO>();
        for (var user : users) {
            if (user == null || !positive(user.getId()) || !Objects.equals(request.tenantId(), user.getTenantId())
                    || !Objects.equals(0, user.getStatus()) || byId.put(user.getId(), user) != null)
                return new NotReady("ROSTER_LEADER_INVALID", "下发部门负责人账号身份、租户或启用状态无效");
        }
        var missing = leaderIds.stream().filter(id -> !byId.containsKey(id)).toList();
        if (!missing.isEmpty()) return new NotReady("ROSTER_LEADER_INVALID", "下发部门负责人不存在或未启用：" + missing);
        var scopes = departments.entrySet().stream().map(entry -> new DccDistributionRosterSnapshot.Department(
                entry.getKey(), List.of(entry.getValue().getLeaderUserId()))).toList();
        // Match the existing DATETIME(6) precision so the persisted snapshot hash survives a read/retry.
        var snapshotAt = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        var snapshot = new DccDistributionRosterSnapshot(request.tenantId(), request.controlledFileId(), request.versionNo(),
                request.approvalProcessInstanceId(), snapshotAt, "DEPARTMENT_LEADER_FIRST_DISPATCH_V1", scopes);
        var identity = new TreeMap<String, Object>();
        identity.put("sourceSystem", "SYSTEM_USER_DIRECTORY"); identity.put("tenantId", request.tenantId().toString());
        identity.put("batchId", request.batchId().toString()); identity.put("sourceEventId", request.sourceEventId().toString());
        identity.put("eventKey", request.eventKey()); identity.put("masterId", request.masterId().toString());
        identity.put("controlledFileId", request.controlledFileId().toString()); identity.put("versionNo", request.versionNo());
        identity.put("approvalProcessInstanceId", request.approvalProcessInstanceId()); identity.put("savedDepartmentIds", request.savedDepartmentIds());
        return new Ready(snapshot, JsonUtils.toJsonString(identity),
                "正式生效后通知部门负责人；负责人指定人员后形成该版本的签收义务");
    }
    private static boolean positive(Long value) { return value != null && value > 0; }
    private static boolean text(String value) { return value != null && !value.isBlank(); }
}
