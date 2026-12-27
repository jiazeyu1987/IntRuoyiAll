package cn.iocoder.yudao.module.dcc.service.file;

import java.util.List;

/** Only server-confirmed facts belong here. The signer's opinion is stored separately. */
public record DccSignoffAssignmentFacts(Long departmentId, List<Assignee> assignees,
                                        String assignmentPayloadHash, String relationPayloadHash) {
    public record Assignee(Long userId, Long departmentId) {}

    public DccSignoffAssignmentFacts {
        assignees = List.copyOf(assignees);
    }
}
