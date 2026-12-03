package cn.iocoder.yudao.module.system.dal.mysql.permission;

import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Set;

@Mapper
public interface TenantCommonMenuMapper {
    @Select("SELECT menu_id FROM system_tenant_common_menu WHERE tenant_id=#{tenant}")
    Set<Long> configured(@Param("tenant") Long tenant);

    // Scope the base rows explicitly. Walk only selected paths and require every ancestor to
    // remain enabled and included in the current package; do not confer an ancestor's actions.
    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    @Select("""
        WITH RECURSIVE menu_path (id, parent_id, permission, package_id, menu_ids) AS (
          SELECT m.id, m.parent_id, m.permission, t.package_id, p.menu_ids
          FROM system_tenant_common_menu c
          JOIN system_users u ON u.tenant_id=c.tenant_id AND u.id=#{user} AND u.status=0 AND u.deleted=0
          JOIN system_tenant t ON t.id=c.tenant_id AND t.status=0 AND t.deleted=0 AND t.expire_time>CURRENT_TIMESTAMP
          LEFT JOIN system_tenant_package p ON p.id=t.package_id AND p.deleted=0 AND p.status=0
          JOIN system_menu m ON m.id=c.menu_id AND m.status=0 AND m.deleted=0
          WHERE c.tenant_id=#{tenant} AND (t.package_id=0 OR JSON_CONTAINS(p.menu_ids, CAST(m.id AS JSON)))
          UNION ALL
          SELECT child.id, parent.parent_id, child.permission, child.package_id, child.menu_ids
          FROM menu_path child JOIN system_menu parent ON parent.id=child.parent_id
          WHERE parent.status=0 AND parent.deleted=0 AND
                (child.package_id=0 OR JSON_CONTAINS(child.menu_ids, CAST(parent.id AS JSON)))
        )
        SELECT id, permission FROM menu_path WHERE parent_id=0
        """)
    List<MenuDO> effective(@Param("tenant") Long tenant, @Param("user") Long user);

    @Delete("DELETE FROM system_tenant_common_menu WHERE tenant_id=#{tenant}")
    int clear(@Param("tenant") Long tenant);

    @Insert({"<script>INSERT INTO system_tenant_common_menu (tenant_id,menu_id) VALUES",
            "<foreach collection='ids' item='id' separator=','>(#{tenant},#{id})</foreach></script>"})
    int insertMenus(@Param("tenant") Long tenant, @Param("ids") Set<Long> ids);
}
