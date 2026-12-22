package cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo;

import java.time.LocalDateTime;
import java.util.List;

/** Explicit response contracts; all externally exposed identifiers are strings. */
public final class DccQmsFolderDownloadGrantVO {
    private DccQmsFolderDownloadGrantVO() {}

    public record Save(List<Long> deptIds, List<Long> userIds) {}
    public record Department(String id, String name) {}
    public record User(String id, String nickname, String deptId, String deptName) {}
    public record Options(List<Department> departments, List<User> users) {}
    public record Inherited(String folderId, String folderName,
                            List<String> deptIds, List<String> userIds) {}
    public record Audit(String subjectType, String subjectId, String grantedBy,
                        LocalDateTime grantedAt) {}
    public record View(String folderId, List<String> deptIds, List<String> userIds,
                       List<Inherited> inheritedFrom, List<Audit> grantAudit) {}
}
