package cn.iocoder.yudao.module.dcc.dal.mysql.projectcode;

import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccQmsFolderDownloadGrantVO.Department;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccQmsFolderDownloadGrantVO.User;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/** Every query explicitly binds tenant ownership, including organization and library joins. */
@Mapper
public interface DccQmsFolderDownloadGrantMapper {
    record Folder(Long id, Long projectId, Long parentId, String name) {}
    record Grant(Long folderId, String subjectType, Long subjectId,
                 Long grantedBy, LocalDateTime grantedAt) {}
    record Subject(String type, Long id) {}

    @Select("""
        SELECT f.id, f.project_code_id AS projectId, f.parent_id AS parentId, f.name
        FROM dcc_project_folder f
        JOIN dcc_project_code p ON p.id=f.project_code_id AND p.tenant_id=f.tenant_id
        WHERE f.tenant_id=#{tenant} AND f.id=#{folder} AND f.active=1 AND f.deleted=0
          AND p.deleted=0 AND p.status='ENABLE' AND p.library_scope='QMS'
        FOR UPDATE
        """)
    Folder lockFolder(@Param("tenant") Long tenant, @Param("folder") Long folder);

    @Select("""
        SELECT id, project_code_id AS projectId, parent_id AS parentId, name
        FROM dcc_project_folder
        WHERE tenant_id=#{tenant} AND project_code_id=#{project} AND deleted=0 AND active=1
        """)
    List<Folder> folders(@Param("tenant") Long tenant, @Param("project") Long project);

    @Select("""
        SELECT id FROM system_users
        WHERE tenant_id=#{tenant} AND id=#{id} AND status=0 AND deleted=0
        """)
    Long validUser(@Param("tenant") Long tenant, @Param("id") Long id);

    @Select("""
        <script>
        SELECT id FROM system_users
        WHERE tenant_id=#{tenant} AND status=0 AND deleted=0 AND id IN
        <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
        </script>
        """)
    Set<Long> validUsers(@Param("tenant") Long tenant, @Param("ids") Collection<Long> ids);

    @Select("""
        <script>
        SELECT id FROM system_dept
        WHERE tenant_id=#{tenant} AND status=0 AND deleted=0 AND id IN
        <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
        </script>
        """)
    Set<Long> validDepartments(@Param("tenant") Long tenant, @Param("ids") Collection<Long> ids);

    @Select("""
        SELECT g.folder_id AS folderId, g.subject_type AS subjectType,
               g.subject_id AS subjectId, g.granted_by AS grantedBy, g.granted_at AS grantedAt
        FROM dcc_qms_folder_download_grant g
        JOIN dcc_project_folder f ON f.id=g.folder_id AND f.tenant_id=g.tenant_id
        WHERE g.tenant_id=#{tenant} AND f.project_code_id=#{project} AND f.deleted=0 AND f.active=1
        ORDER BY g.folder_id,g.subject_type,g.subject_id
        """)
    List<Grant> grants(@Param("tenant") Long tenant, @Param("project") Long project);

    @Delete("DELETE FROM dcc_qms_folder_download_grant WHERE tenant_id=#{tenant} AND folder_id=#{folder}")
    void clear(@Param("tenant") Long tenant, @Param("folder") Long folder);

    @Insert("""
        <script>
        INSERT INTO dcc_qms_folder_download_grant
            (tenant_id,folder_id,subject_type,subject_id,granted_by,granted_at) VALUES
        <foreach collection="subjects" item="subject" separator=",">
            (#{tenant},#{folder},#{subject.type},#{subject.id},#{actor},CURRENT_TIMESTAMP)
        </foreach>
        </script>
        """)
    void addAll(@Param("tenant") Long tenant, @Param("folder") Long folder,
                @Param("actor") Long actor, @Param("subjects") List<Subject> subjects);

    // The system user department is system_users.dept_id. system_user_post is a position binding,
    // not department membership (AdminUserMapper.selectListByDeptIds uses dept_id as well).
    @Select("""
        SELECT DISTINCT g.folder_id
        FROM dcc_qms_folder_download_grant g
        JOIN dcc_project_folder f ON f.id=g.folder_id AND f.tenant_id=g.tenant_id
            AND f.active=1 AND f.deleted=0
        JOIN dcc_project_code p ON p.id=f.project_code_id AND p.tenant_id=f.tenant_id
            AND p.deleted=0 AND p.status='ENABLE' AND p.library_scope='QMS'
        JOIN system_users u ON u.id=#{user} AND u.tenant_id=g.tenant_id AND u.status=0 AND u.deleted=0
        WHERE g.tenant_id=#{tenant} AND (
            (g.subject_type='USER' AND g.subject_id=u.id) OR
            (g.subject_type='DEPT' AND g.subject_id=u.dept_id AND EXISTS (
                SELECT 1 FROM system_dept d WHERE d.id=u.dept_id AND d.tenant_id=g.tenant_id
                    AND d.status=0 AND d.deleted=0)))
        """)
    Set<Long> roots(@Param("tenant") Long tenant, @Param("user") Long user);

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
          AND folder.deleted=0 AND folder.active=1
        WHERE f.tenant_id=#{tenant} AND f.id=#{file} AND f.dcc_project_code_id=#{project}
          AND f.status='ACTIVE' AND f.controlled_time IS NOT NULL AND f.activated_time IS NOT NULL AND f.deleted=0
        """)
    Long currentFolder(@Param("tenant") Long tenant, @Param("project") Long project, @Param("file") Long file);

    @Select("""
        SELECT CAST(id AS CHAR) AS id,name FROM system_dept
        WHERE tenant_id=#{tenant} AND status=0 AND deleted=0 ORDER BY id
        """)
    List<Department> departments(@Param("tenant") Long tenant);

    @Select("""
        SELECT CAST(u.id AS CHAR) AS id,u.nickname,CAST(u.dept_id AS CHAR) AS deptId,d.name AS deptName
        FROM system_users u LEFT JOIN system_dept d ON d.id=u.dept_id AND d.tenant_id=u.tenant_id
            AND d.status=0 AND d.deleted=0
        WHERE u.tenant_id=#{tenant} AND u.status=0 AND u.deleted=0 ORDER BY u.id
        """)
    List<User> users(@Param("tenant") Long tenant);
}
