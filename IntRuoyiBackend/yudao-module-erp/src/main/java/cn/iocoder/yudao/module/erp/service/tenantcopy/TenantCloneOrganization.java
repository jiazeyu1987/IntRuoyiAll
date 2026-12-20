package cn.iocoder.yudao.module.erp.service.tenantcopy;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import cn.iocoder.yudao.module.system.enums.permission.DataScopeEnum;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.erp.service.tenantcopy.TenantCloneScope.*;

/** Explicit projection: never read credentials, login state, signature data or attachment URLs. */
@Component
@RequiredArgsConstructor
class TenantCloneOrganization {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;
    private final PermissionService permissions;
    private final ApprovalAuthorityApi authority;
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    record Dept(long id, String name, long parent, int sort, long leader, String phone, String email, int status) {}
    record Code(long id, String name, String code, int sort, int status, String remark) {}
    record Role(Code info, Long category, int type, int scope, Set<Long> departments) {}
    record User(long id, String username, String canonical, String nickname, String remark, Long dept,
                long supervisor, Set<Long> posts, String email, String mobile, int sex) {}
    record Snapshot(List<Dept> departments, List<Code> posts, List<Code> categories, List<Role> roles,
                    List<User> users, Map<Long, Set<Long>> menus, Map<Long, Set<Long>> grants,
                    long excludedRoles, long excludedGrants, boolean copyUsers) {
        List<ErpTenantCopyService.TableCount> counts(Set<TenantCloneScope> scopes) {
            List<ErpTenantCopyService.TableCount> result = new ArrayList<>();
            if (scopes.contains(DEPARTMENTS)) result.add(new ErpTenantCopyService.TableCount("system_dept", "部门", departments.size()));
            if (scopes.contains(POSTS)) result.add(new ErpTenantCopyService.TableCount("system_post", "组织角色", posts.size()));
            if (scopes.contains(ROLES)) {
                result.add(new ErpTenantCopyService.TableCount("system_role_category", "角色分类（不含内置菜单分类）", categories.stream().filter(c -> !c.code.equals("menu")).count()));
                result.add(new ErpTenantCopyService.TableCount("system_role", "权限角色", roles.size()));
                result.add(new ErpTenantCopyService.TableCount("system_role_menu", "角色菜单授权", size(menus)));
            }
            if (copyUsers) {
                result.add(new ErpTenantCopyService.TableCount("system_users", "用户（停用，需独立重置）", users.size()));
                result.add(new ErpTenantCopyService.TableCount("system_user_post", "用户组织角色关联", users.stream().mapToLong(u -> u.posts.size()).sum()));
                result.add(new ErpTenantCopyService.TableCount("system_user_role", "用户权限角色关联", size(grants)));
            }
            return result;
        }
    }

    private static long size(Map<Long, Set<Long>> links) {
        return links.values().stream().mapToLong(Set::size).sum();
    }

    Snapshot read(long source, Set<TenantCloneScope> scopes, Set<Long> allowedMenus) {
        validateSchema(scopes);
        boolean withUsers = scopes.contains(USERS);
        List<Dept> depts = scopes.contains(DEPARTMENTS) ? jdbc.query("""
                SELECT id,name,parent_id,sort,leader_user_id,phone,email,status FROM system_dept
                WHERE tenant_id=? AND deleted=0 ORDER BY id""", (rs,i) -> new Dept(rs.getLong(1),rs.getString(2),
                rs.getLong(3),rs.getInt(4),rs.getLong(5),rs.getString(6),rs.getString(7),rs.getInt(8)), source) : List.of();
        List<Code> posts = scopes.contains(POSTS) ? codes("system_post", source) : List.of();
        Set<Long> deptIds = depts.stream().map(Dept::id).collect(Collectors.toSet());
        Set<Long> postIds = posts.stream().map(Code::id).collect(Collectors.toSet());
        List<Code> categories = new ArrayList<>();
        List<Role> roles = new ArrayList<>();
        Map<Long, Set<Long>> menus = new TreeMap<>(), grants = new TreeMap<>();
        Set<Long> protectedRoles = new HashSet<>(), roleIds = new HashSet<>();
        if (scopes.contains(ROLES)) {
            categories.addAll(codes("system_role_category", source));
            var categoryIds = categories.stream().map(Code::id).collect(Collectors.toSet());
            var activeDeptIds = depts.stream().filter(dept -> dept.status == 0).map(Dept::id).collect(Collectors.toSet());
            var allRoles = jdbc.query("""
                    SELECT id,name,code,sort,status,remark,category_id,type,data_scope,data_scope_dept_ids
                    FROM system_role WHERE tenant_id=? AND deleted=0 ORDER BY id""", (rs,i) -> new Role(
                    new Code(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getInt(4),rs.getInt(5),rs.getString(6)),
                    rs.getObject(7, Long.class),rs.getInt(8),rs.getInt(9),ids(rs.getString(10), "角色数据范围")), source);
            for (Role role : allRoles) {
                if (RoleCodeEnum.isAdminRole(role.info.code.trim().toLowerCase(Locale.ROOT))) {
                    protectedRoles.add(role.info.id);
                    continue;
                }
                requireRef(categoryIds, role.category, "角色分类");
                if (!Arrays.asList(DataScopeEnum.ARRAYS).contains(role.scope))
                    throw new ErpOperationRejectedException("角色数据范围类型非法：" + role.info.id);
                role.departments.forEach(id -> requireRef(activeDeptIds, id, "角色数据范围（要求启用部门）"));
                roles.add(role);
                roleIds.add(role.info.id);
            }
            menus.putAll(links(source, "system_role_menu", "role_id", "menu_id"));
            menus.keySet().removeAll(protectedRoles);
            Set<Long> existingMenus = new HashSet<>(jdbc.queryForList("SELECT id FROM system_menu WHERE deleted=0",Long.class));
            for (var entry : menus.entrySet()) {
                requireRef(roleIds, entry.getKey(), "授权角色");
                for (long id : entry.getValue()) {
                    requireRef(existingMenus, id, "角色菜单");
                    if (!allowedMenus.contains(id)) throw new ErpOperationRejectedException("目标套餐不包含来源角色菜单：" + id);
                }
            }
        }
        List<User> users = new ArrayList<>();
        long excludedGrants = 0;
        if (withUsers) {
            users.addAll(jdbc.query("""
                    SELECT id,username,canonical_username,nickname,remark,dept_id,direct_supervisor_user_id,
                           post_ids,email,mobile,sex FROM system_users WHERE tenant_id=? AND deleted=0 ORDER BY id""",
                    (rs,i) -> new User(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),
                            rs.getObject(6,Long.class),rs.getLong(7),ids(rs.getString(8),"用户岗位"),rs.getString(9),
                            rs.getString(10),rs.getInt(11)),source));
            var userIds = users.stream().map(User::id).collect(Collectors.toSet());
            var bindings = links(source, "system_user_post", "user_id", "post_id");
            grants.putAll(links(source, "system_user_role", "user_id", "role_id"));
            if (!userIds.containsAll(bindings.keySet()) || !userIds.containsAll(grants.keySet()))
                throw new ErpOperationRejectedException("来源岗位或角色绑定指向不存在的用户");
            for (User user : users) {
                if (user.canonical == null || user.canonical.isBlank()) throw new ErpOperationRejectedException("来源用户缺少规范账号：" + user.id);
                requireRef(deptIds, user.dept, "用户部门");
                requireRef(userIds, user.supervisor, "直属上级");
                if (!user.posts.equals(bindings.getOrDefault(user.id, Set.of())) || !postIds.containsAll(user.posts))
                    throw new ErpOperationRejectedException("来源岗位绑定不一致或缺失，用户编号：" + user.id);
                var assigned = grants.get(user.id);
                if (assigned != null) {
                    int before = assigned.size();
                    assigned.removeAll(protectedRoles);
                    excludedGrants += before - assigned.size();
                    if (!roleIds.containsAll(assigned)) throw new ErpOperationRejectedException("来源用户关联的角色不存在：" + user.id);
                }
            }
            for (var dept : depts) requireRef(userIds, dept.leader, "部门负责人");
        }
        for (var dept : depts) requireRef(deptIds, dept.parent, "上级部门");
        checkHierarchy(depts.stream().collect(Collectors.toMap(Dept::id, Dept::parent)), "上级部门");
        checkHierarchy(users.stream().collect(Collectors.toMap(User::id, User::supervisor)), "直属上级");
        return new Snapshot(depts,posts,categories,roles,users,menus,grants,protectedRoles.size(),excludedGrants,withUsers);
    }

    /** Authorization-bearing tables are allow-listed; new relationships require a human mapping decision. */
    private void validateSchema(Set<TenantCloneScope> scopes) {
        if (scopes.contains(DEPARTMENTS)) checkReferences("system_dept", Set.of("parent_id", "leader_user_id"));
        if (scopes.contains(POSTS)) checkReferences("system_post", Set.of());
        if (scopes.contains(ROLES)) {
            checkReferences("system_role_category", Set.of());
            checkReferences("system_role", Set.of("category_id", "data_scope_dept_ids"));
            checkReferences("system_role_menu", Set.of("role_id", "menu_id"));
        }
        if (scopes.contains(USERS)) {
            checkReferences("system_users", Set.of("dept_id", "direct_supervisor_user_id", "post_ids"));
            checkReferences("system_user_post", Set.of("user_id", "post_id"));
            checkReferences("system_user_role", Set.of("user_id", "role_id"));
        }
    }

    private void checkReferences(String table, Set<String> mapped) {
        jdbc.query("SELECT * FROM " + table + " WHERE 1=0", result -> {
            var metadata = result.getMetaData();
            for (int i = 1; i <= metadata.getColumnCount(); i++) {
                String column = metadata.getColumnName(i).toLowerCase(Locale.ROOT);
                if ((column.endsWith("_id") || column.endsWith("_ids")) && !column.equals("tenant_id") && !mapped.contains(column))
                    throw new ErpOperationRejectedException("未定义组织数据关联规则：" + table + "." + column);
            }
            return null;
        });
    }

    private List<Code> codes(String table, long source) {
        return jdbc.query("SELECT id,name,code,sort,status,remark FROM " + table + " WHERE tenant_id=? AND deleted=0 ORDER BY id",
                (rs,i) -> new Code(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getInt(4),rs.getInt(5),rs.getString(6)),source);
    }

    private Map<Long, Set<Long>> links(long tenant, String table, String owner, String ref) {
        Map<Long, Set<Long>> links = new TreeMap<>();
        jdbc.query("SELECT " + owner + "," + ref + " FROM " + table + " WHERE tenant_id=? AND deleted=0", rs -> {
            long left = rs.getLong(1), right = rs.getLong(2);
            if (left <= 0 || right <= 0 || !links.computeIfAbsent(left, k -> new TreeSet<>()).add(right))
                throw new ErpOperationRejectedException("来源关系非法或重复：" + table);
        }, tenant);
        return links;
    }

    private static Set<Long> ids(String raw, String field) {
        Set<Long> result = new TreeSet<>();
        if (raw == null || raw.isEmpty() && field.equals("角色数据范围")) return result;
        try {
            var node = JSON.readTree(raw);
            if (!node.isArray()) throw new ErpOperationRejectedException(field + "格式应为数组");
            for (var id : node) {
                if ((!id.isIntegralNumber() && !id.isTextual()) || !id.asText().matches("[1-9][0-9]*") || !result.add(Long.parseLong(id.asText())))
                    throw new ErpOperationRejectedException(field + "编号非法或重复");
            }
        } catch (JsonProcessingException | NumberFormatException ex) {
            throw new ErpOperationRejectedException(field + "格式错误", ex);
        }
        return result;
    }

    private static void checkHierarchy(Map<Long,Long> parents, String label) {
        Set<Long> checked = new HashSet<>();
        for (long start : parents.keySet()) {
            Set<Long> path = new HashSet<>();
            long id = start;
            while (id != 0 && !checked.contains(id)) {
                if (!path.add(id)) throw new ErpOperationRejectedException(label + "存在循环引用：" + id);
                id = parents.get(id);
            }
            checked.addAll(path);
        }
    }

    private static void requireRef(Set<Long> ids, Long id, String label) {
        if (id != null && id != 0 && !ids.contains(id)) throw new ErpOperationRejectedException(label + "引用缺失：" + id);
    }

    /** The built-in administrator and its menu category belong to the target. Never replace them. */
    void checkTarget(long target, Long contact, Set<TenantCloneScope> scopes, Snapshot data, int quota, boolean lock) {
        String suffix = lock ? " FOR UPDATE" : "";
        if (scopes.contains(DEPARTMENTS)) requireEmpty("system_dept", target, "", suffix);
        if (scopes.contains(POSTS)) requireEmpty("system_post", target, "", suffix);
        if (scopes.contains(ROLES)) {
            requireEmpty("system_role", target, " AND code <> 'tenant_admin'", suffix);
            requireEmpty("system_role_category", target, " AND code <> 'menu'", suffix);
            menuCategory(target, suffix);
        }
        if (data.copyUsers) {
            var users = jdbc.queryForList("SELECT id,canonical_username,mobile,email FROM system_users WHERE tenant_id=?" + suffix,target);
            if (users.size() != 1 || !Objects.equals(contact, ((Number)users.get(0).get("id")).longValue())
                    || jdbc.queryForList("SELECT id FROM system_users WHERE tenant_id=? AND id=? AND deleted=0 AND status=0", target,contact).isEmpty())
                throw new ErpOperationRejectedException("目标用户列表不是初始管理员状态，不能覆盖或合并");
            var admin = users.get(0);
            validateAdmin(data, quota, (String)admin.get("canonical_username"), (String)admin.get("mobile"), (String)admin.get("email"));
        }
    }

    static void validateAdmin(Snapshot data, int quota, String username, String phone, String email) {
        if (data.users.size() + 1 > quota) throw new ErpOperationRejectedException("账号额度不足，需要包含独立管理员共 " + (data.users.size()+1) + " 个账号");
        for (User user : data.users) {
            if (user.canonical.equalsIgnoreCase(username) || (phone != null && !phone.isBlank() && phone.equals(user.mobile))
                    || (email != null && !email.isBlank() && email.equalsIgnoreCase(user.email)))
                throw new ErpOperationRejectedException("目标管理员账号、手机或邮箱与来源用户冲突，请使用独立的管理员资料");
        }
    }

    private void requireEmpty(String table, long target, String filter, String suffix) {
        if (!jdbc.queryForList("SELECT id FROM " + table + " WHERE tenant_id=?" + filter + " LIMIT 1" + suffix,target).isEmpty())
            throw new ErpOperationRejectedException("目标已有数据或历史记录，不覆盖：" + table);
    }

    private long menuCategory(long target, String suffix) {
        var ids = jdbc.queryForList("SELECT id FROM system_role_category WHERE tenant_id=? AND code='menu' AND deleted=0" + suffix, Long.class,target);
        if (ids.size() != 1) throw new ErpOperationRejectedException("目标缺少唯一的内置菜单角色分类");
        return ids.get(0);
    }

    /** Called in the target context and the same transaction as tenant creation and ERP inserts. */
    void write(Snapshot data, long source, long target, String operator) {
        write(data, source, target, operator, null, null);
    }

    Map<String, Map<Long, Long>> write(Snapshot data, long source, long target, String operator, Long sourceContact, Long targetContact) {
        var revision = authority.lockTenantApprovalAuthority(target);
        Map<Long,Long> departments = new HashMap<>(), roles = new HashMap<>(), users = new HashMap<>();
        Map<Long,Long> posts = insertCodes(data.posts, "system_post", target, operator);
        Map<Long,Long> categories = insertCodes(data.categories, "system_role_category", target, operator);
        for (var dept : data.departments) {
            departments.put(dept.id, insert(target,operator,"system_dept","name,parent_id,sort,phone,email,status",
                    dept.name,0,dept.sort,dept.phone,dept.email,dept.status));
        }
        for (var role : data.roles) {
            Code c = role.info;
            long id = insert(target,operator,"system_role","name,code,sort,status,remark,category_id,type,data_scope,data_scope_dept_ids",
                    c.name,c.code,c.sort,c.status,c.remark,map(categories,role.category),role.type,role.scope,remap(departments,role.departments).toString());
            roles.put(c.id,id);
        }
        for (var u : data.users) {
            var mapped = remap(posts,u.posts);
            if (Objects.equals(sourceContact, u.id)) {
                int changed = jdbc.update("""
                        UPDATE system_users SET nickname=?,remark=?,dept_id=?,post_ids=?,email=?,mobile=?,sex=?
                        WHERE tenant_id=? AND id=? AND canonical_username=? AND deleted=0""",
                        u.nickname,u.remark,map(departments,u.dept),mapped.toString(),u.email,u.mobile,u.sex,
                        target,targetContact,u.canonical);
                if (changed != 1) throw new ErpOperationRejectedException("新租户联系人身份不一致");
                users.put(u.id, targetContact);
                for (long post : mapped) insert(target,operator,"system_user_post","user_id,post_id",targetContact,post);
                continue;
            }
            // An unusable independent secret, not a shared initial credential. No PIN or signature grant is copied.
            long id = insert(target,operator,"system_users", "username,canonical_username,nickname,remark,dept_id,post_ids,email,mobile,sex,"
                    + "status,password,password_update_time,password_credential_status", u.username,u.canonical,u.nickname,u.remark,
                    map(departments,u.dept),mapped.toString(),u.email,u.mobile,u.sex,1,passwords.encode(UUID.randomUUID().toString()),
                    java.sql.Timestamp.from(java.time.Instant.now()),"RESET_REQUIRED");
            users.put(u.id,id);
            for (long post : mapped) insert(target,operator,"system_user_post","user_id,post_id",id,post);
        }
        for (var dept : data.departments) {
            if (dept.parent != 0 || data.copyUsers && dept.leader != 0) {
                int updated = jdbc.update("UPDATE system_dept SET parent_id=?,leader_user_id=? WHERE tenant_id=? AND id=?",
                        map(departments,dept.parent), data.copyUsers && dept.leader != 0 ? map(users,dept.leader) : null,
                        target,departments.get(dept.id));
                if (updated != 1) throw new ErpOperationRejectedException("克隆部门关联失败");
            }
        }
        for (var u : data.users) {
            if (u.supervisor != 0 && jdbc.update("UPDATE system_users SET direct_supervisor_user_id=?,direct_supervisor_revision=1 WHERE tenant_id=? AND id=?",
                    map(users,u.supervisor),target,users.get(u.id)) != 1) throw new ErpOperationRejectedException("克隆直属上级失败");
        }
        authority.incrementLockedAuthorityRevision(target, revision.revision());
        String reason = "租户克隆：" + source + " → " + target;
        data.menus.forEach((old, menus) -> permissions.assignTenantRoleMenu(target,map(roles,old),menus,"system:tenant:update",
                reason, "tenant.clone.role:" + target + ":" + roles.get(old)));
        data.grants.forEach((old, assigned) -> {
            if (assigned.isEmpty()) return;
            String key = "tenant.clone.user:" + target + ":" + users.get(old);
            if (Objects.equals(old, sourceContact)) {
                permissions.initializeContactBusinessRoles(target,targetContact,remap(roles,assigned),reason,key);
            } else {
                permissions.initializeClonedUserRoles(target,map(users,old),remap(roles,assigned),reason,key);
            }
        });
        verifyLinks(target, "system_role_menu", "role_id", "menu_id", roles, data.menus, null);
        var ordinaryUsers = new HashMap<>(users);
        if (sourceContact != null) {
            ordinaryUsers.remove(sourceContact);
            var expected = remap(roles,data.grants.getOrDefault(sourceContact,Set.of()));
            expected.add(jdbc.queryForObject("SELECT id FROM system_role WHERE tenant_id=? AND code='tenant_admin' AND deleted=0",Long.class,target));
            if (!expected.equals(links(target,"system_user_role","user_id","role_id").get(targetContact)))
                throw new ErpOperationRejectedException("管理员业务角色核验失败");
        }
        verifyLinks(target, "system_user_role", "user_id", "role_id", ordinaryUsers, data.grants, roles);
        verifyLinks(target, "system_user_post", "user_id", "post_id", users,
                data.users.stream().collect(Collectors.toMap(User::id, User::posts)), posts);
        return Map.of("system_users", Map.copyOf(users), "system_dept", Map.copyOf(departments),
                "system_post", Map.copyOf(posts), "system_role", Map.copyOf(roles));
    }

    private void verifyLinks(long target, String table, String owner, String ref, Map<Long,Long> ids,
                             Map<Long,Set<Long>> expected, Map<Long,Long> remapping) {
        if (ids.isEmpty()) return;
        var actual = links(target,table,owner,ref);
        ids.forEach((old,id) -> {
            var values = expected.getOrDefault(old, Set.of());
            if (!actual.getOrDefault(id,Set.of()).equals(remapping == null ? values : remap(remapping,values)))
                throw new ErpOperationRejectedException("克隆后关联校验失败：" + table);
        });
    }

    private Map<Long,Long> insertCodes(List<Code> rows, String table, long target, String operator) {
        Map<Long,Long> ids = new HashMap<>();
        for (var row : rows) {
            long id = table.equals("system_role_category") && row.code.equals("menu") ? menuCategory(target, " FOR UPDATE")
                    : insert(target,operator,table,"name,code,sort,status,remark",row.name,row.code,row.sort,row.status,row.remark);
            ids.put(row.id,id);
        }
        return ids;
    }

    private long insert(long target, String operator, String table, String columns, Object... values) {
        String sql = "INSERT INTO " + table + " (tenant_id,creator,updater," + columns + ") VALUES (?,?,?,"
                + String.join(",",Collections.nCopies(values.length,"?")) + ")";
        var keys = new GeneratedKeyHolder();
        int affected = jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql, new String[]{"id"});
            statement.setLong(1,target);
            statement.setString(2,operator);
            statement.setString(3,operator);
            for (int i=0; i<values.length; i++) statement.setObject(i+4, values[i]);
            return statement;
        }, keys);
        if (affected != 1 || keys.getKey() == null || keys.getKey().longValue() <= 0)
            throw new ErpOperationRejectedException("克隆未生成新编号：" + table);
        return keys.getKey().longValue();
    }

    private static Long map(Map<Long,Long> ids, Long old) {
        if (old == null || old == 0) return old;
        if (!ids.containsKey(old)) throw new ErpOperationRejectedException("缺少关联编号映射：" + old);
        return ids.get(old);
    }

    private static Set<Long> remap(Map<Long,Long> ids, Set<Long> old) {
        return old.stream().map(id -> map(ids,id)).collect(Collectors.toCollection(TreeSet::new));
    }
}
