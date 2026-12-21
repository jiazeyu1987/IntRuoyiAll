package cn.iocoder.yudao.module.erp.service.tenantcopy;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.tenantcopy.TenantCloneController;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.api.permission.dto.ApprovalAuthorityRevisionDTO;
import cn.iocoder.yudao.module.system.controller.admin.tenant.vo.tenant.TenantSaveReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantDO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantPackageDO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.tenant.TenantPackageService;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import org.junit.jupiter.api.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.module.erp.service.tenantcopy.TenantCloneScope.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Embedded relational integration: real selection, foreign-key mapping, SQL, counts and transaction rollback. */
class TenantCloneTest {
    private JdbcTemplate db;
    private TransactionTemplate tx;
    private TenantCloneService service;
    private TenantService tenants;
    private TenantPackageService packages;
    private PermissionService permissions;
    private ErpKingdeeConfigService config;
    private ErpTenantCopyService erp;
    private ErpKingdeeSourceLock sourceLock;
    private final List<String> allOrg = List.of("DEPARTMENTS","ROLES","POSTS","USERS");

    @BeforeEach void prepare() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        db = new JdbcTemplate(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        table("system_tenant", "name varchar(60),status int default 0,package_id bigint,expire_time timestamp default '2099-01-01'");
        table("system_users", "username varchar(64),canonical_username varchar(64),nickname varchar(40),dept_id bigint,"
                + "post_ids varchar(300),direct_supervisor_user_id bigint,direct_supervisor_revision bigint default 0,"
                + "email varchar(128),mobile varchar(20),sex int default 0,status int default 0,password varchar(128),"
                + "password_credential_status varchar(32),password_update_time timestamp,signature_pin_hash varchar(100),avatar varchar(50)");
        table("system_dept", "name varchar(60),parent_id bigint,leader_user_id bigint,phone varchar(15),email varchar(100),sort int,status int");
        String code = "name varchar(60),code varchar(60),sort int,status int default 0";
        table("system_post",code);
        table("system_role_category",code);
        table("system_role",code + ",type int,category_id bigint,data_scope int,data_scope_dept_ids varchar(100)");
        table("system_menu", "permission varchar(100)");
        db.update("INSERT INTO system_menu(id) VALUES (71),(88),(99)");
        table("system_user_role", "user_id bigint,role_id bigint");
        table("system_user_post", "user_id bigint,post_id bigint");
        table("system_role_menu", "role_id bigint,menu_id bigint");
        db.execute("CREATE TABLE system_tenant_clone_template (id bigint AUTO_INCREMENT PRIMARY KEY,tenant_id bigint, creator bigint,name varchar(60),scope_codes varchar(2048), unique(tenant_id,creator,name))");
        db.update("INSERT INTO system_tenant(id,name,package_id) VALUES (1,'platform',0),(2,'source',9),(3,'target',9)");
        db.update("INSERT INTO system_role(id,tenant_id,code,status,category_id,data_scope,data_scope_dept_ids) VALUES "
                + "(1,1,'super_admin',0,null,1,'[]'),(20,2,'tenant_admin',0,90,1,'[]'),(21,2,'reviewer',0,91,2,'[43]'),(30,3,'tenant_admin',0,99,1,'[]')");
        db.update("INSERT INTO system_role_category(id,tenant_id,code) VALUES(90,2,'menu'),(91,2,'quality'),(99,3,'menu')");
        db.update("INSERT INTO system_dept(id,tenant_id,name,parent_id,leader_user_id) VALUES (43,2,'child',44,11),(44,2,'parent',0,null)");
        db.update("INSERT INTO system_post(id,tenant_id,code) VALUES (55,2,'engineer')");
        db.update("INSERT INTO system_users(id,tenant_id,username,canonical_username,dept_id,direct_supervisor_user_id,post_ids) VALUES "
                + "(1,1,'platform','platform',null,null,null),(10,2,'member','member',43,11,'[55]'),(11,2,'lead','lead',44,null,'[]'),(31,3,'target','target',null,null,null)");
        db.update("UPDATE system_users SET signature_pin_hash='source-only', avatar='private-object' WHERE tenant_id=2");
        db.update("INSERT INTO system_user_role(tenant_id,user_id,role_id) VALUES (1,1,1),(2,10,21),(2,11,20),(3,31,30)");
        db.update("INSERT INTO system_user_post(tenant_id,user_id,post_id) VALUES(2,10,55)");
        db.update("INSERT INTO system_role_menu(tenant_id,role_id,menu_id) VALUES(2,21,71),(2,20,99),(3,30,88)");
        tenants = mock(TenantService.class);
        when(tenants.getTenant(anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(0);
            return new TenantDO().setId(id).setName("T"+id).setContactUserId(31L).setPackageId(id==1 ? 0L : 9L).setAccountCount(20);
        });
        packages = mock(TenantPackageService.class);
        when(packages.validTenantPackage(9L)).thenReturn(new TenantPackageDO().setMenuIds(Set.of(71L)));
        var authority = mock(ApprovalAuthorityApi.class);
        when(authority.lockTenantApprovalAuthority(anyLong())).thenAnswer(i -> new ApprovalAuthorityRevisionDTO(i.getArgument(0),1L));
        permissions = mock(PermissionService.class);
        doAnswer(inv -> {
            assertEquals(TenantContextHolder.getTenantId(), inv.<Long>getArgument(0));
            for (long menu : inv.<Set<Long>>getArgument(2)) db.update("INSERT INTO system_role_menu(tenant_id,role_id,menu_id) VALUES(?,?,?)", inv.getArgument(0),inv.getArgument(1),menu);
            return null;
        }).when(permissions).assignTenantRoleMenu(anyLong(),anyLong(),anySet(),anyString(),anyString(),anyString());
        doAnswer(inv -> {
            for (long role : inv.<Set<Long>>getArgument(2)) db.update("INSERT INTO system_user_role(tenant_id,user_id,role_id) VALUES(?,?,?)",inv.getArgument(0),inv.getArgument(1),role);
            return null;
        }).when(permissions).initializeClonedUserRoles(anyLong(),anyLong(),anySet(),anyString(),anyString());
        var org = new TenantCloneOrganization(db,new BCryptPasswordEncoder(4),permissions,authority);
        var redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked") ValueOperations<String,String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        var tickets = new HashMap<String,String>();
        doAnswer(inv -> tickets.put(inv.getArgument(0),inv.getArgument(1))).when(ops).set(anyString(),anyString(),any(java.time.Duration.class));
        when(ops.getAndDelete(anyString())).thenAnswer(inv -> tickets.remove(inv.getArgument(0)));
        config = mock(ErpKingdeeConfigService.class);
        erp = mock(ErpTenantCopyService.class);
        sourceLock = mock(ErpKingdeeSourceLock.class);
        service = new TenantCloneService(db,tenants,packages,erp,config,sourceLock,org,redis);
        login(1L,1L);
    }

    private void table(String table,String columns) {
        db.execute("CREATE TABLE " + table + " (id bigint AUTO_INCREMENT PRIMARY KEY,tenant_id bigint,deleted int default 0,"
                + "creator varchar(64),updater varchar(64),remark varchar(128)," + columns + ")");
    }
    private void login(long tenant, long id) {
        TenantContextHolder.setTenantId(tenant);
        var actor = new LoginUser().setTenantId(tenant).setId(id).setUserType(cn.iocoder.yudao.framework.common.enums.UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor,null,List.of()));
    }
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); TenantContextHolder.clear(); }
    private TenantCloneService.Request req(List<String> scopes, String ticket) {
        return new TenantCloneService.Request(2L,3L,null,scopes,ticket);
    }
    private int count(String table, int target) {
        return db.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id=?",Integer.class,target);
    }

    @Test void onlyPermanentPlatformSuperAdminInOwnContextCanAccessAnyAction() {
        var req = req(allOrg,null);
        TenantContextHolder.setTenantId(3L);
        assertThrows(AccessDeniedException.class,service::catalog);
        login(2,10);
        db.update("UPDATE system_role SET code='super_admin' WHERE id=21");
        assertThrows(AccessDeniedException.class,() -> service.preview(req));
        assertThrows(AccessDeniedException.class,() -> service.execute(req));
        assertThrows(AccessDeniedException.class,() -> service.saveTemplate(new TenantCloneService.SaveTemplate("A",allOrg)));
        assertThrows(AccessDeniedException.class,() -> service.deleteTemplate(1));
        login(1,1);
        db.update("UPDATE system_role SET status=1 WHERE id=1");
        assertThrows(AccessDeniedException.class,service::catalog);
        db.update("UPDATE system_role SET status=0,code='tenant_admin' WHERE id=1");
        assertThrows(AccessDeniedException.class,service::catalog);
    }

    @Test void onlyExplicitBusinessRejectionsCanExposeMessages() throws NoSuchMethodException {
        var resolver = new org.springframework.web.method.annotation.ExceptionHandlerMethodResolver(TenantCloneController.class);
        assertNull(resolver.resolveMethod(new IllegalStateException("internal dependency failure")));
        var rejected = assertThrows(ErpOperationRejectedException.class, () -> service.preview(req(List.of("USERS"),null)));
        assertNotNull(resolver.resolveMethod(rejected));
        var controller = new TenantCloneController(service);
        assertTrue(controller.rejected(rejected).getMsg().contains("必要依赖"));
        for (String name : List.of("preview", "execute")) {
            var handler = TenantCloneController.class.getMethod(name, TenantCloneService.Request.class);
            var log = handler.getAnnotation(cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog.class);
            assertFalse(log.requestEnable());
            assertEquals(name.equals("execute"), log.responseEnable());
        }
    }

    @Test void templatesPrivateScopesOnlyAndNeverExpandOnTheirOwn() {
        service.saveTemplate(new TenantCloneService.SaveTemplate("组织",allOrg));
        var personal = service.catalog();
        assertEquals(1,personal.templates().size());
        assertEquals(new HashSet<>(allOrg),new HashSet<>(personal.templates().get(0).scopes()));
        assertEquals(2,personal.targets().size());
        assertThrows(IllegalStateException.class,() -> service.saveTemplate(new TenantCloneService.SaveTemplate("组织",allOrg)));
        db.update("INSERT INTO system_tenant_clone_template(tenant_id,creator,name,scope_codes) VALUES(1,2,'other','POSTS')");
        assertThrows(IllegalStateException.class,()->service.deleteTemplate(3));
        service.deleteTemplate(personal.templates().get(0).id());
        assertTrue(service.catalog().templates().isEmpty());
    }

    @Test void neverAutoAddsModulesOrFallsBackToFullCopy() {
        assertThrows(IllegalStateException.class,()->service.preview(req(List.of("USERS"),null)));
        assertThrows(IllegalStateException.class,()->validate(List.of("REQUIREMENTS","ORDERS")));
        assertThrows(IllegalStateException.class,()->validate(List.of("FUTURE")));
        assertThrows(IllegalStateException.class,()->owner("erp_future"));
        assertEquals(ErpTenantCopyCatalog.tables(),tables(EnumSet.allOf(TenantCloneScope.class)));
        assertThrows(IllegalStateException.class,()->service.preview(new TenantCloneService.Request(1L,3L,null,allOrg,null)));
        assertThrows(IllegalStateException.class,()->service.preview(new TenantCloneService.Request(2L,2L,null,allOrg,null)));
        var only = List.of("POSTS");
        var preview = service.preview(req(only,null));
        assertEquals(1L,preview.total());
        assertEquals(0,count("system_post",3));
        var completed = tx.execute(status -> service.execute(req(only,preview.previewId())));
        assertTrue(completed.copied());
        assertEquals(1,count("system_post",3));
        assertEquals(0,count("system_dept",3));
        assertEquals(1,count("system_users",3));
        verifyNoInteractions(permissions,config);
        assertThrows(IllegalStateException.class,()->service.preview(req(only,null)));
    }

    @Test void validatesAndRemapsEntireOrganizationWithoutCopyingSecretsOrAdminGrants() {
        var preview = service.preview(req(allOrg,null));
        assertFalse(preview.copied());
        assertEquals(1,count("system_users",3));
        assertEquals(2,preview.tables().stream().filter(t -> t.table().equals("system_users")).findFirst().orElseThrow().count());
        var completed = tx.execute(status -> service.execute(req(allOrg,preview.previewId())));
        assertEquals(preview.total(),completed.total());
        assertEquals(3,count("system_users",3));
        assertEquals(2,count("system_user_role",3));
        assertEquals(2,count("system_role_menu",3));
        assertEquals(1L,TenantContextHolder.getTenantId());
        assertEquals(1,db.queryForObject("""
                SELECT count(*) FROM system_users u JOIN system_users boss ON boss.id=u.direct_supervisor_user_id
                  JOIN system_dept d ON d.id=u.dept_id AND d.leader_user_id=boss.id
                  JOIN system_dept parent ON d.parent_id=parent.id AND parent.id=boss.dept_id
                  JOIN system_user_post up ON up.user_id=u.id JOIN system_post p ON p.id=up.post_id
                  JOIN system_user_role ur ON ur.user_id=u.id JOIN system_role r ON r.id=ur.role_id
                  JOIN system_role_category c ON c.id=r.category_id JOIN system_role_menu rm ON rm.role_id=r.id
                 WHERE u.username='member' AND u.tenant_id=3 AND boss.tenant_id=3 AND p.tenant_id=3
                   AND c.tenant_id=3 AND r.tenant_id=3 AND d.tenant_id=3 AND parent.tenant_id=3 AND rm.menu_id=71
                   AND u.status=1 AND u.password_credential_status='RESET_REQUIRED' AND u.avatar IS NULL
                   AND u.signature_pin_hash IS NULL AND r.data_scope_dept_ids=concat('[',d.id,']')
                   AND u.post_ids=concat('[',p.id,']') AND c.code='quality' AND r.code='reviewer'""",Integer.class));
        assertEquals(1,db.queryForObject("SELECT count(*) FROM system_user_role WHERE tenant_id=3 AND role_id=30 AND user_id=31",Integer.class));
        assertEquals(2,count("system_users",2));
    }

    @Test void businessCopyUsesSelectedSourceAndRejectsPlatformExistingNamesAndImpersonation() {
        var provisioner = new BusinessTenantProvisioner(service,
                new TenantCloneOrganization(db,new BCryptPasswordEncoder(4),permissions,mock(ApprovalAuthorityApi.class)),
                tenants,packages,config,db);
        var business=new TenantDO().setId(2L).setName("任意业务公司").setContactUserId(11L).setPackageId(9L).setAccountCount(20);
        when(tenants.getTenant(2L)).thenReturn(business);
        var plan=provisioner.inspect(2L,"独立副本",false);
        assertEquals(2L,plan.source());
        assertEquals(9L,plan.packageId());
        assertEquals("任意业务公司",plan.sourceName());
        assertEquals(2,plan.users());
        assertThrows(IllegalStateException.class,()->provisioner.inspect(1L,"禁止平台副本",false));
        when(tenants.getTenantByName("已有租户")).thenReturn(business);
        assertThrows(IllegalStateException.class,()->provisioner.inspect(2L,"已有租户",false));
        assertThrows(IllegalStateException.class,()->provisioner.inspect(2L," 名称 ",false));
        login(2L,11L);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->provisioner.inspect(2L,"独立副本",false));
        verify(tenants,never()).createTenant(any());
    }

    @Test void businessCopyReusesContactAndAddsOnlyItsBusinessGrants() {
        var authority = mock(ApprovalAuthorityApi.class);
        when(authority.lockTenantApprovalAuthority(3L)).thenReturn(new ApprovalAuthorityRevisionDTO(3L,1L));
        var org = new TenantCloneOrganization(db,new BCryptPasswordEncoder(4),permissions,authority);
        db.update("UPDATE system_users SET username='lead',canonical_username='lead' WHERE id=31");
        db.update("INSERT INTO system_user_role(tenant_id,user_id,role_id) VALUES(2,11,21)");
        var data = org.read(2L,EnumSet.of(DEPARTMENTS,ROLES,POSTS,USERS),Set.of(71L));
        doAnswer(inv -> {
            for (long role : inv.<Set<Long>>getArgument(2)) {
                assertNotEquals(30L,role);
                db.update("INSERT INTO system_user_role(tenant_id,user_id,role_id) VALUES(3,31,?)",role);
            }
            return null;
        }).when(permissions).initializeContactBusinessRoles(eq(3L),eq(31L),anySet(),anyString(),anyString());
        var ids = tx.execute(status -> ErpTenantCopyService.inTenant(3L, () -> org.write(data,2L,3L,"1",11L,31L))).get("system_users");
        assertEquals(31L,ids.get(11L));
        assertEquals(2,count("system_users",3));
        assertEquals(3,count("system_user_role",3));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM system_user_role WHERE tenant_id=3 AND role_id=30 AND user_id=31",Integer.class));
        verify(permissions).initializeClonedUserRoles(eq(3L),eq(ids.get(10L)),anySet(),anyString(),anyString());
    }

    @Test void precheckStopsOnMissingRelationsOutOfPackageAndStaleApproval() {
        assertThrows(IllegalStateException.class,()->service.execute(req(allOrg,null)));
        var ticket = service.preview(req(allOrg,null)).previewId();
        db.update("UPDATE system_dept SET name='renamed' WHERE id=44");
        assertThrows(IllegalStateException.class,()->service.execute(req(allOrg,ticket)));
        db.update("UPDATE system_dept SET name='parent' WHERE id=44");
        assertThrows(IllegalStateException.class,()->service.execute(req(allOrg,ticket)));
        db.update("UPDATE system_user_post SET post_id=99 WHERE tenant_id=2");
        assertThrows(IllegalStateException.class,()->service.preview(req(allOrg,null)));
        when(packages.validTenantPackage(9L)).thenReturn(new TenantPackageDO().setMenuIds(Set.of(78L)));
        var error = assertThrows(IllegalStateException.class,()->service.preview(req(allOrg,null)));
        assertTrue(error.getMessage().contains("套餐"));
        assertEquals(0,count("system_post",3));
    }

    @Test void schemaDriftAndCircularDepartmentsStopBeforeAnyWrites() {
        db.update("UPDATE system_dept SET parent_id=43 WHERE id=44");
        assertThrows(IllegalStateException.class,()->service.preview(req(allOrg,null)));
        db.update("UPDATE system_dept SET parent_id=0 WHERE id=44");
        db.execute("ALTER TABLE system_users ADD COLUMN future_manager_id bigint");
        assertThrows(IllegalStateException.class,()->service.preview(req(allOrg,null)));
        assertDoesNotThrow(()->service.preview(req(List.of("POSTS"),null)));
        assertEquals(1,count("system_users",3));
    }

    @Test void failedPermissionPersistenceRollsBackAllOrganizationRows() {
        var ticket = service.preview(req(allOrg,null)).previewId();
        doNothing().when(permissions).initializeClonedUserRoles(anyLong(),anyLong(),anySet(),anyString(),anyString());
        assertThrows(IllegalStateException.class,()->tx.execute(status -> service.execute(req(allOrg,ticket))));
        assertEquals(1,count("system_users",3));
        assertEquals(1,count("system_role",3));
        assertEquals(0,count("system_post",3));
        assertEquals(0,count("system_dept",3));
        assertEquals(1L,TenantContextHolder.getTenantId());
    }

    @Test void combinedErpAndOrganizationCloneIsAtomicAndRejectsActiveSync() {
        table("erp_kingdee_inventory_list","name varchar(40)");
        table("erp_kingdee_table_auto_sync_plan","enabled int");
        db.update("INSERT INTO erp_kingdee_inventory_list(tenant_id,name) VALUES(2,'source'),(1,'unrelated')");
        db.update("INSERT INTO erp_kingdee_table_auto_sync_plan(tenant_id,enabled) VALUES(3,1)");
        var scopes = new ArrayList<>(allOrg);
        scopes.add("INVENTORY");
        when(sourceLock.acquire()).thenReturn(mock(org.redisson.api.RLock.class));
        assertThrows(IllegalStateException.class,()->service.preview(req(scopes,null)));
        db.update("UPDATE erp_kingdee_table_auto_sync_plan SET enabled=0 WHERE tenant_id=3");
        when(config.isExternalWriteEnabled()).thenReturn(true);
        assertThrows(IllegalStateException.class,()->service.preview(req(scopes,null)));
        when(config.isExternalWriteEnabled()).thenReturn(false);
        var ticket = service.preview(req(scopes,null)).previewId();
        doThrow(new IllegalStateException("authorization denied")).when(permissions).initializeClonedUserRoles(
                anyLong(),anyLong(),anySet(),anyString(),anyString());
        assertThrows(IllegalStateException.class, () -> tx.execute(status -> service.execute(req(scopes,ticket))));
        verify(erp).validateTarget(2L,3L,true);
        assertEquals(0,count("erp_kingdee_inventory_list",3));
        assertEquals(1,count("erp_kingdee_inventory_list",2));
        assertEquals(1,count("system_users",3));
        var selected = List.of("INVENTORY", "POSTS");
        String approved = service.preview(req(selected,null)).previewId();
        var saved = tx.execute(status -> service.execute(req(selected,approved)));
        assertEquals(2L,saved.total());
        assertEquals(1,count("erp_kingdee_inventory_list",3));
        assertEquals(1,count("system_post",3));
        assertEquals(1,count("system_users",3));
        assertEquals(1L,TenantContextHolder.getTenantId());
    }

    @Test void newTenantCreationParticipatesInSameTransaction() {
        var form = new TenantSaveReqVO().setName("new").setContactName("owner").setUsername("independent")
                .setPassword("A9!" + UUID.randomUUID()).setAccountCount(10).setExpireTime(LocalDateTime.now().plusYears(1))
                .setPackageId(9L).setStatus(0);
        when(tenants.createTenant(form)).thenAnswer(call -> {
            db.update("INSERT INTO system_tenant(id,name,package_id) VALUES(4,'new',9)");
            return 4L;
        });
        var only = List.of("POSTS");
        var preview = service.preview(new TenantCloneService.Request(2L,null,form,only,null));
        verify(tenants,never()).createTenant(any());
        var cmd = new TenantCloneService.Request(2L,null,form,only,preview.previewId());
        doThrow(new IllegalStateException("write flag failed")).when(config).updateExternalWriteEnabled(false);
        assertThrows(IllegalStateException.class,()->tx.execute(status -> service.execute(cmd)));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM system_tenant WHERE id=4",Integer.class));
        doNothing().when(config).updateExternalWriteEnabled(false);
        var next = service.preview(new TenantCloneService.Request(2L,null,form,only,null));
        var saved = tx.execute(status -> service.execute(new TenantCloneService.Request(2L,null,form,only,next.previewId())));
        assertEquals(4L,saved.targetTenantId());
        assertEquals(1,count("system_post",4));
        assertEquals(1L,TenantContextHolder.getTenantId());
    }
}
