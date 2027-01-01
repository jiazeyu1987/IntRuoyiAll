package cn.iocoder.yudao.module.system.dal.mysql.permission;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.UserRoleDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import cn.hutool.core.collection.CollectionUtil;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;
import java.util.Set;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Mapper
public interface UserRoleMapper extends BaseMapperX<UserRoleDO> {

    @Select("SELECT dept_id FROM system_role_department WHERE tenant_id=#{tenant} AND role_id=#{role}")
    Set<Long> departmentIds(@Param("tenant") Long tenant, @Param("role") Long role);

    @Delete("DELETE FROM system_role_department WHERE tenant_id=#{tenant} AND role_id=#{role}")
    int clearDepartments(@Param("tenant") Long tenant, @Param("role") Long role);

    @Insert({"<script>INSERT INTO system_role_department (tenant_id,role_id,dept_id) VALUES",
            "<foreach collection='ids' item='id' separator=','>(#{tenant},#{role},#{id})</foreach></script>"})
    int insertDepartments(@Param("tenant") Long tenant, @Param("role") Long role, @Param("ids") Set<Long> ids);

    @Select("SELECT user_id FROM system_role_department_exclusion WHERE tenant_id=#{tenant} AND role_id=#{role}")
    Set<Long> excludedIds(@Param("tenant") Long tenant, @Param("role") Long role);

    @Delete("DELETE FROM system_role_department_exclusion WHERE tenant_id=#{tenant} AND role_id=#{role}")
    int clearExclusions(@Param("tenant") Long tenant, @Param("role") Long role);

    @Delete("DELETE FROM system_role_department_exclusion WHERE tenant_id=#{tenant} AND user_id=#{user}")
    int deleteUserExclusions(@Param("tenant") Long tenant, @Param("user") Long user);

    @Insert({"<script>INSERT INTO system_role_department_exclusion (tenant_id,role_id,user_id) VALUES",
            "<foreach collection='ids' item='id' separator=','>(#{tenant},#{role},#{id})</foreach></script>"})
    int insertExclusions(@Param("tenant") Long tenant, @Param("role") Long role, @Param("ids") Set<Long> ids);

    // Resolve membership from the current organization, never from cached or copied user grants.
    // Scope every table explicitly so resolving the actor's own data permissions cannot recurse.
    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    @Select("""
        <script>
        WITH RECURSIVE covered (tenant_id, role_id, dept_id) AS (
          SELECT g.tenant_id, g.role_id, d.id FROM system_role_department g
          JOIN system_dept d ON d.tenant_id=g.tenant_id AND d.id=g.dept_id AND d.deleted=0 AND d.status=0
          JOIN system_role r ON r.tenant_id=g.tenant_id AND r.id=g.role_id AND r.deleted=0
          WHERE g.tenant_id=#{tenant}
          <if test="roles != null">AND g.role_id IN
            <foreach collection="roles" item="id" open="(" separator="," close=")">#{id}</foreach>
          </if>
          UNION ALL
          SELECT c.tenant_id, c.role_id, d.id FROM covered c
          JOIN system_dept d ON d.tenant_id=c.tenant_id AND d.parent_id=c.dept_id AND d.deleted=0 AND d.status=0
        )
        SELECT DISTINCT u.id AS user_id, c.role_id FROM covered c
        JOIN system_users u ON u.tenant_id=c.tenant_id AND u.dept_id=c.dept_id AND u.deleted=0 AND u.status=0
        LEFT JOIN system_role_department_exclusion e
          ON e.tenant_id=c.tenant_id AND e.role_id=c.role_id AND e.user_id=u.id
        WHERE e.user_id IS NULL
        <if test="users != null">AND u.id IN
          <foreach collection="users" item="id" open="(" separator="," close=")">#{id}</foreach>
        </if>
        </script>
        """)
    List<UserRoleDO> departmentMembers(@Param("tenant") Long tenant, @Param("roles") Collection<Long> roles,
                                       @Param("users") Collection<Long> users);

    // Flush the calling session's cache after MyBatis-Plus batch inserts in a separate batch session.
    @org.apache.ibatis.annotations.Select("SELECT * FROM system_user_role WHERE tenant_id=#{tenantId} AND user_id=#{userId} AND deleted=0 ORDER BY id FOR UPDATE")
    @org.apache.ibatis.annotations.Options(flushCache = org.apache.ibatis.annotations.Options.FlushCachePolicy.TRUE, useCache = false)
    List<UserRoleDO> selectPermissionRowsForUpdate(@org.apache.ibatis.annotations.Param("tenantId") Long tenantId,
            @org.apache.ibatis.annotations.Param("userId") Long userId);

    default List<UserRoleDO> selectListByUserId(Long userId) {
        return selectList(UserRoleDO::getUserId, userId);
    }

    default void deleteListByUserIdAndRoleIdIds(Long userId, Collection<Long> roleIds) {
        delete(new LambdaQueryWrapper<UserRoleDO>()
                .eq(UserRoleDO::getUserId, userId)
                .in(UserRoleDO::getRoleId, roleIds));
    }

    default void deleteListByUserId(Long userId) {
        delete(new LambdaQueryWrapper<UserRoleDO>().eq(UserRoleDO::getUserId, userId));
    }

    default void deleteListByRoleId(Long roleId) {
        delete(new LambdaQueryWrapper<UserRoleDO>().eq(UserRoleDO::getRoleId, roleId));
    }

    default List<UserRoleDO> selectListByRoleIds(Collection<Long> roleIds) {
        return selectList(UserRoleDO::getRoleId, roleIds);
    }

    default Map<Long, Long> selectCountMapByRoleIds(Collection<Long> roleIds) {
        if (CollectionUtil.isEmpty(roleIds)) {
            return Collections.emptyMap();
        }
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<UserRoleDO>()
                .select("role_id", "COUNT(*) AS assigned_user_count")
                .in("role_id", roleIds)
                .groupBy("role_id"));
        return result.stream().collect(Collectors.toMap(
                row -> ((Number) row.get("role_id")).longValue(),
                row -> ((Number) row.get("assigned_user_count")).longValue()));
    }

}
