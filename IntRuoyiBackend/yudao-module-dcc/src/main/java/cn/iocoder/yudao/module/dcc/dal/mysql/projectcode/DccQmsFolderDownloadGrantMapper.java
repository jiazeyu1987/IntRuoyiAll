package cn.iocoder.yudao.module.dcc.dal.mysql.projectcode;

import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserServiceImpl;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;


/** Every query explicitly binds tenant ownership, including organization and library joins. */
@Mapper
public interface DccQmsFolderDownloadGrantMapper {
    // Table names are fixed by the enum. No request strings are interpolated into SQL.
    enum Kind {
        DOWNLOAD("dcc_qms_folder_download_grant", "QMS文件夹下载授权"),
        BROWSE("dcc_qms_folder_browse_grant", "QMS文件夹浏览授权");
        public final String table;
        public final String label;
        Kind(String table, String label) { this.table = table; this.label = label; }
        public String getTable() { return table; }
        public String getLabel() { return label; }
    }
    record Folder(Long id, Long projectId, Long parentId, String name) {}
    record Grant(Long folderId, String subjectType, Long subjectId,
                 Long grantedBy, LocalDateTime grantedAt) {}
    record Subject(String type, Long id) {}

    @Select("""
        SELECT f.id, f.project_code_id AS projectId, f.parent_id AS parentId, f.name
        FROM dcc_project_folder f
        JOIN dcc_project_code p ON p.id=f.project_code_id AND p.tenant_id=f.tenant_id
        WHERE f.tenant_id=#{tenant} AND f.id=#{folder} AND f.active=1 AND f.in_archive=0 AND f.deleted=0
          AND p.deleted=0 AND p.status='ENABLE' AND p.library_scope='QMS'
        FOR UPDATE
        """)
    Folder lockFolder(@Param("tenant") Long tenant, @Param("folder") Long folder);

    @Select("""
        SELECT id, project_code_id AS projectId, parent_id AS parentId, name
        FROM dcc_project_folder
        WHERE tenant_id=#{tenant} AND project_code_id=#{project} AND deleted=0 AND active=1 AND in_archive=0 ORDER BY id
        """)
    List<Folder> folders(@Param("tenant") Long tenant, @Param("project") Long project);

    record Dept(Long id, Long parentId, String name, Integer status) {}
    record Member(Long id, String username, String nickname, Long deptId, Integer status,
                  Integer loginLocked, LocalDateTime lockedAt, LocalDateTime deactivated) {
        public String unavailable(LocalDateTime now) {
            if (deactivated != null) return "已停用（离职或转岗）";
            if (!Integer.valueOf(0).equals(status)) return "已停用";
            var user = new AdminUserDO().setLoginLocked(loginLocked).setLoginLockedTime(lockedAt);
            return AdminUserServiceImpl.isLoginLockActive(user, now) ? "临时锁定" : "";
        }
        public String label() { return nickname + "（" + username + "）"; }
    }
    record Position(Long userId, String name) {}
    record LogEntry(Long id, LocalDateTime time, String extra) {}

    @Select("""
        SELECT id, parent_id AS parentId, name, status FROM system_dept
        WHERE tenant_id=#{tenant} AND deleted=0 ORDER BY id
        """)
    List<Dept> departments(@Param("tenant") Long tenant);

    // dept_id is the membership used by AdminUserMapper. Positions are display information only.
    @Select("""
        <script>
        SELECT id, username, nickname, dept_id AS deptId, status, login_locked AS loginLocked, login_locked_time AS lockedAt,
               lifecycle_deactivated_time AS deactivated
        FROM system_users WHERE tenant_id=#{tenant} AND deleted=0
        <if test="user != null">AND id=#{user}</if> ORDER BY id
        </script>
        """)
    List<Member> users(@Param("tenant") Long tenant, @Param("user") Long user);

    @Select("""
        <script>
        SELECT up.user_id AS userId, p.name FROM system_user_post up
        JOIN system_post p ON p.id=up.post_id AND p.tenant_id=up.tenant_id AND p.deleted=0 AND p.status=0
        WHERE up.tenant_id=#{tenant} AND up.deleted=0 AND up.user_id IN
        <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
        ORDER BY up.user_id,p.id
        </script>
        """)
    List<Position> positions(@Param("tenant") Long tenant, @Param("ids") Collection<Long> ids);

    @Select("""
        SELECT g.folder_id AS folderId, g.subject_type AS subjectType,
               g.subject_id AS subjectId, g.granted_by AS grantedBy, g.granted_at AS grantedAt
        FROM ${kind.table} g
        JOIN dcc_project_folder f ON f.id=g.folder_id AND f.tenant_id=g.tenant_id
        WHERE g.tenant_id=#{tenant} AND f.project_code_id=#{project} AND f.deleted=0 AND f.active=1 AND f.in_archive=0
        ORDER BY g.folder_id,g.subject_type,g.subject_id
        """)
    List<Grant> grants(@Param("kind") Kind kind, @Param("tenant") Long tenant, @Param("project") Long project);

    @Delete("""
        <script>
        DELETE FROM ${kind.table} WHERE tenant_id=#{tenant} AND folder_id=#{folder}
        AND (subject_type,subject_id) IN
        <foreach collection="subjects" item="s" open="(" separator="," close=")">(#{s.type},#{s.id})</foreach>
        </script>
        """)
    int remove(@Param("kind") Kind kind, @Param("tenant") Long tenant, @Param("folder") Long folder,
               @Param("subjects") Collection<Subject> subjects);

    @Insert("""
        <script>
        INSERT INTO ${kind.table}
            (tenant_id,folder_id,subject_type,subject_id,granted_by,granted_at) VALUES
        <foreach collection="subjects" item="subject" separator=",">
            (#{tenant},#{folder},#{subject.type},#{subject.id},#{actor},CURRENT_TIMESTAMP)
        </foreach>
        </script>
        """)
    int addAll(@Param("kind") Kind kind, @Param("tenant") Long tenant, @Param("folder") Long folder,
                @Param("actor") Long actor, @Param("subjects") List<Subject> subjects);

    /** Only a current effective version in its actual storage placement can use folder grants. */
    @Select("""
        SELECT folder.id
        FROM dcc_controlled_file f
        JOIN dcc_controlled_file_master m ON m.id=f.master_id AND m.tenant_id=f.tenant_id
          AND m.dcc_project_code_id=f.dcc_project_code_id AND m.current_active_controlled_file_id=f.id AND m.deleted=0
        JOIN dcc_project_code p ON p.id=f.dcc_project_code_id AND p.tenant_id=f.tenant_id
          AND p.library_scope='QMS' AND p.status='ENABLE' AND p.deleted=0
        JOIN dcc_project_file_placement placement ON placement.controlled_file_id=f.id
          AND placement.project_code_id=f.dcc_project_code_id AND placement.tenant_id=f.tenant_id
          AND placement.storage_directory_id=f.directory_id AND placement.deleted=0
        JOIN dcc_project_folder folder ON folder.id=placement.project_folder_id
          AND folder.project_code_id=f.dcc_project_code_id AND folder.tenant_id=f.tenant_id
          AND folder.deleted=0 AND folder.active=1 AND folder.in_archive=0
        WHERE f.tenant_id=#{tenant} AND f.id=#{file} AND f.dcc_project_code_id=#{project}
          AND f.status='ACTIVE' AND f.controlled_time IS NOT NULL AND f.activated_time IS NOT NULL AND f.deleted=0
        """)
    Long currentFolder(@Param("tenant") Long tenant, @Param("project") Long project, @Param("file") Long file);

    @Insert("""
        INSERT INTO system_operate_log
          (tenant_id, user_id, user_type, type, sub_type, biz_id, action, success, extra)
        VALUES (#{tenant}, #{actor}, #{userType}, #{kind.label}, '变更直接授权', #{folder}, #{action}, 1, #{extra})
        """)
    int log(@Param("kind") Kind kind, @Param("tenant") Long tenant, @Param("folder") Long folder, @Param("actor") Long actor,
            @Param("userType") Integer userType, @Param("action") String action, @Param("extra") String extra);

    @Select("""
        SELECT id,create_time AS time,extra FROM system_operate_log
        WHERE tenant_id=#{tenant} AND biz_id=#{folder} AND type=#{kind.label}
          AND sub_type='变更直接授权' AND success=1 AND deleted=0 ORDER BY create_time DESC,id DESC
        """)
    List<LogEntry> history(@Param("kind") Kind kind, @Param("tenant") Long tenant, @Param("folder") Long folder);
}
