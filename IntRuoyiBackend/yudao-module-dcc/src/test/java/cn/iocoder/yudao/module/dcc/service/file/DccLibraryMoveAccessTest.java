package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccLibraryMoveAccessTest {
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void enabledV2RolesMustCoverBothEndsEvenWithAllMenuPermissions() {
        TenantContextHolder.setTenantId(1L);
        var db = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1"));
        db.execute("CREATE TABLE system_role_category(id bigint, tenant_id bigint,name varchar,deleted int,status int)");
        db.execute("CREATE TABLE system_role(id bigint,tenant_id bigint,category_id bigint,name varchar,deleted int,status int)");
        db.update("INSERT INTO system_role_category VALUES(1,1,'文控 2.0',0,0),(2,1,'文控',0,0),(3,2,'文控2.0',0,0)");
        db.update("""
                INSERT INTO system_role VALUES(1,1,1,'文控（文控2.0迁移）',0,0),
                (2,1,1,'QMS文件夹编辑（原授权）',0,0),(3,1,1,'通用文件夹编辑（原授权）',0,0),
                (4,1,2,'文控',0,0),(5,2,3,'文控',0,0),(6,1,1,'文控',0,1),(7,1,1,'文控',1,0)
                """);
        var perms = mock(PermissionApi.class);
        var users = mock(AdminUserApi.class);
        when(users.getUser(7L)).thenReturn(new AdminUserRespDTO().setId(7L).setTenantId(1L).setStatus(0));
        when(perms.hasAnyPermissions(eq(7L),anyString())).thenReturn(true);
        var service = new DccLibraryMoveAccess(perms,users,db);
        Set<Long> roles = new HashSet<>(Set.of(4L,5L,6L,7L));
        when(perms.getUserRoleIdListByUserId(7L)).thenReturn(roles);
        for (int mask=0;mask<8;mask++) {
            Set<String> allowed = new HashSet<>();
            for(int i=0;i<3;i++) {
                if ((mask & (1<<i))!=0) roles.add(1L+i); else roles.remove(1L+i);
            }
            if (roles.contains(1L)) {
                allowed.add("ARCHIVE");
                if (roles.contains(2L)) allowed.add("QMS");
                if (roles.contains(3L)) allowed.add("GENERAL");
            }
            assertEquals(allowed,service.scopes(7L));
            for (String a: List.of("ARCHIVE","GENERAL","QMS")) for (String b:List.of("ARCHIVE","GENERAL","QMS")) {
                if (allowed.contains(a) && allowed.contains(b)) service.require(7L,a,b);
                else assertThrows(ServiceException.class,()->service.require(7L,a,b));
            }
        }
        db.update("UPDATE system_role_category SET status=1 WHERE id=1");
        assertTrue(service.scopes(7L).isEmpty());
    }
}
