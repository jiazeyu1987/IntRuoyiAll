package cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo;

import java.time.LocalDateTime;
import java.util.List;

/** Explicit response contracts; all externally exposed identifiers are strings. */
public final class DccQmsFolderDownloadGrantVO {
    private DccQmsFolderDownloadGrantVO() {}

    public record Save(List<Long> deptIds, List<Long> userIds, String revision, String preview,
                       @com.fasterxml.jackson.annotation.JsonProperty(access=com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
                       String signaturePassword) {
        public Save(List<Long> deptIds, List<Long> userIds, String revision, String preview) {
            this(deptIds, userIds, revision, preview, null);
        }
    }
    public record Filter(Save draft, Long department, String keyword, Boolean granted,
                         int page, int size, boolean allResults) {}
    public record Department(String id, String parentId, String name, String supervisor,
                             int count, boolean enabled, boolean covered) {}
    public record User(String id, String nickname, String username, String department, String positions,
                       String unavailable, List<String> sources, boolean selectable) {}
    public record Target(String type, String id, String name) {}
    public record Change(String actor, String path, List<Target> added, List<Target> removed,
                         int before, int after) {}
    public record History(String id, LocalDateTime time, Change change) {}
    public record Page<T>(List<T> list, int total) {}
    public record Options(List<Department> departments, Page<User> users, int eligible,
                          List<String> eligibleIds, List<Target> selected, Change change,
                          int gained, int lost, List<String> retained, int children, String preview) {}
    public record Inherited(String folderId, String folderName, List<String> deptIds, List<String> userIds) {}
    public record Audit(String subjectType, String subjectId, String grantedBy, LocalDateTime grantedAt) {}
    public record View(String folderId, List<String> deptIds, List<String> userIds,
                       List<Inherited> inheritedFrom, List<Audit> grantAudit, String path,
                       String revision, List<Target> direct) {}
}
