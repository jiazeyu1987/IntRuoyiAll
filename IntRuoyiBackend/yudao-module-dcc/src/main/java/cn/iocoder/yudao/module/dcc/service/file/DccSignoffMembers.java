package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileTaskAssigneeSnapshotDO;
import java.util.*;

/** Each department keeps its original obligation and an exact roster of actual signing tasks. */
public final class DccSignoffMembers {
    private DccSignoffMembers() {}
    public record Member(Long userId, String name, String taskId, String executionId) {}

    public static List<Member> read(DccControlledFileTaskAssigneeSnapshotDO row) {
        if (row.getAssignmentSignatureId() == null) return List.of();
        // Rows signed before multiple assignment was introduced retain their original single task.
        if (row.getSignoffMembersJson() == null) return List.of(new Member(row.getAssigneeUserId(),
                row.getAssigneeName(), row.getBpmTaskId(), row.getNodeInstanceId()));
        var members = JsonUtils.parseArray(row.getSignoffMembersJson(), Member.class);
        var users = new HashSet<Long>();
        var tasks = new HashSet<String>();
        if (members == null || members.isEmpty()) throw invalid();
        for (var member : members) {
            if (member == null || member.userId() == null || member.userId() <= 0
                    || member.name() == null || member.name().isBlank()
                    || member.taskId() == null || member.taskId().isBlank()
                    || member.executionId() == null || member.executionId().isBlank()
                    || !users.add(member.userId()) || !tasks.add(member.taskId())) throw invalid();
        }
        var first = members.get(0);
        if (!Objects.equals(first.userId(), row.getAssigneeUserId())
                || !Objects.equals(first.taskId(), row.getBpmTaskId())
                || !Objects.equals(first.executionId(), row.getNodeInstanceId())) throw invalid();
        return List.copyOf(members);
    }

    public static boolean containsUser(DccControlledFileTaskAssigneeSnapshotDO row, Long userId) {
        return read(row).stream().anyMatch(member -> Objects.equals(userId, member.userId()));
    }

    public static boolean matchesTask(DccControlledFileTaskAssigneeSnapshotDO row, String taskId, String executionId) {
        return read(row).stream().anyMatch(member -> Objects.equals(taskId, member.taskId())
                && Objects.equals(executionId, member.executionId()));
    }

    public static boolean matches(DccControlledFileTaskAssigneeSnapshotDO row, Long userId, String taskId, String executionId) {
        return read(row).stream().anyMatch(member -> Objects.equals(userId, member.userId())
                && Objects.equals(taskId, member.taskId()) && Objects.equals(executionId, member.executionId()));
    }

    private static IllegalStateException invalid() { return new IllegalStateException("会签人员与正式指派任务快照不一致"); }
}
