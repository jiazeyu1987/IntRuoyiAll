package cn.iocoder.yudao.module.dcc.service.projectcode;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.*;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessServiceImpl;
import cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectConfigurationAuditService;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccProjectFolderMaintenanceService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccLibraryFolderMaintenanceTest {
    final DccProjectCodeMapper projects = mock(DccProjectCodeMapper.class);
    final DccProjectFolderMapper folders = mock(DccProjectFolderMapper.class);
    final PermissionApi permissions = mock(PermissionApi.class);
    final AdminUserApi users = mock(AdminUserApi.class);
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final GxpAuditService audit = mock(GxpAuditService.class);
    final DccProjectFolderMaintenanceService service = new DccProjectFolderMaintenanceService();
    final DccProjectAccessServiceImpl access = new DccProjectAccessServiceImpl();
    final DccProjectCodeDO project = DccProjectCodeDO.builder().id(10L).status("ENABLE").build();

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        project.setTenantId(1L);
        when(projects.selectById(10L)).thenReturn(project);
        when(projects.selectByIdForUpdate(10L)).thenReturn(project);
        when(users.getUser(7L)).thenReturn(new AdminUserRespDTO().setId(7L).setTenantId(1L).setStatus(0));
        ReflectionTestUtils.setField(access,"projectCodeMapper",projects);
        ReflectionTestUtils.setField(access,"permissionApi",permissions);
        ReflectionTestUtils.setField(access,"adminUserApi",users);
        ReflectionTestUtils.setField(service,"projects",projects);
        ReflectionTestUtils.setField(service,"folders",folders);
        ReflectionTestUtils.setField(service,"permissions",permissions);
        ReflectionTestUtils.setField(service,"access",access);
        ReflectionTestUtils.setField(service,"reasons",new DccProjectConfigurationAuditService());
        ReflectionTestUtils.setField(service,"audit",audit);
        ReflectionTestUtils.setField(service,"jdbc",jdbc);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }
    DccProjectFolderMaintenanceService.Save input() {
        return new DccProjectFolderMaintenanceService.Save(null,0L,"目录",0,"维护目录");
    }
    @ParameterizedTest
    @ValueSource(strings={"deleted", "placement", "storage", "missing", "reference", "child"})
    void folderDeletionChecksRealOccupancy(String scenario) {
        project.setLibraryScope("PROJECT");
        project.setProjectLeaderUserId(7L);
        ReflectionTestUtils.setField(service,"access",mock(cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService.class));
        var folder = new DccProjectFolderDO();
        folder.setId(20L); folder.setTenantId(1L); folder.setProjectCodeId(10L); folder.setActive(true);
        when(folders.selectByIdForUpdate(10L,20L)).thenReturn(folder);
        var db = new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1"));
        ReflectionTestUtils.setField(service,"jdbc",db);
        db.execute("CREATE TABLE dcc_project_folder(id bigint, tenant_id bigint, project_code_id bigint, parent_id bigint, deleted int, active int)");
        db.execute("CREATE TABLE dcc_project_file_placement(id bigint, tenant_id bigint, project_code_id bigint, project_folder_id bigint, controlled_file_id bigint, deleted int)");
        db.execute("CREATE TABLE dcc_project_folder_storage_mapping(tenant_id bigint, project_code_id bigint, project_folder_id bigint, storage_directory_id bigint)");
        db.execute("CREATE TABLE dcc_controlled_file(id bigint, tenant_id bigint, directory_id bigint, deleted int)");
        db.execute("CREATE TABLE dcc_project_file_reference(id bigint, tenant_id bigint, project_id bigint, folder_id bigint)");
        db.update("INSERT INTO dcc_project_folder VALUES(20,1,10,0,0,1)");
        db.update("INSERT INTO dcc_project_folder_storage_mapping VALUES(1,10,20,30)");
        db.update("INSERT INTO dcc_project_file_placement VALUES(1,1,10,20,41,0),(2,1,10,20,42,0)");
        db.update("INSERT INTO dcc_controlled_file VALUES(41,1,30,1),(42,1,30,1),(43,2,30,0)");
        switch (scenario) {
            case "placement" -> db.update("UPDATE dcc_controlled_file SET deleted=0,directory_id=31 WHERE id=41");
            case "storage" -> db.update("INSERT INTO dcc_controlled_file VALUES(44,1,30,0)");
            case "missing" -> db.update("DELETE FROM dcc_controlled_file WHERE id=41");
            case "reference" -> db.update("INSERT INTO dcc_project_file_reference VALUES(1,1,10,20)");
            case "child" -> db.update("INSERT INTO dcc_project_folder VALUES(21,1,10,20,0,1)");
        }
        if ("deleted".equals(scenario)) {
            service.delete(7L,10L,20L,true,"删除空目录");
            verify(audit).append(any());
            assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_project_file_placement",Integer.class));
        } else {
            var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                    () -> service.delete(7L,10L,20L,true,"删除非空目录"));
            assertEquals(1_080_090_011,error.getCode());
            verifyNoInteractions(audit);
        }
        assertEquals("deleted".equals(scenario) ? 1 : 0,
                db.queryForObject("SELECT deleted FROM dcc_project_folder WHERE id=20",Integer.class));
    }

    @ParameterizedTest @ValueSource(strings={"QMS","GENERAL"})
    void documentControlCanCreateButCannotDeleteWithoutSignature(String scope) {
        project.setLibraryScope(scope);
        when(permissions.hasAnyPermissions(7L,"dcc:library:"+scope.toLowerCase(Locale.ROOT)+":edit")).thenReturn(true);
        var row = new DccProjectFolderDO();row.setId(20L);row.setTenantId(1L);row.setProjectCodeId(10L);row.setActive(true);
        when(folders.listByProjectForUpdate(10L)).thenReturn(List.of());
        when(folders.insert(any(DccProjectFolderDO.class))).thenAnswer(call -> {call.<DccProjectFolderDO>getArgument(0).setId(20L);return 1;});
        when(folders.selectById(20L)).thenReturn(row);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.save(7L,10L,input()));
        when(permissions.hasAnyRoles(7L,"doc_control","super_admin","tenant_admin")).thenReturn(true);
        var signer = mock(cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccFolderSignature.class);
        ReflectionTestUtils.setField(service,"signer",signer);
        assertSame(row,service.save(7L,10L,new DccProjectFolderMaintenanceService.Save(null,0L,"目录",0,"维护目录","test-pin")));
        if ("QMS".equals(scope)) verify(signer).sign(any(),eq(7L),eq("CREATE"),eq("20"),anyString(),anyString(),anyString(),eq("test-pin"));
        else verifyNoInteractions(signer);
        when(jdbc.queryForList(anyString(),eq(Long.class),eq(1L),eq(10L),eq(20L)))
                .thenReturn(List.of(20L),List.of(),List.of(),List.of());
        when(folders.selectByIdForUpdate(10L,20L)).thenReturn(row);
        when(jdbc.update(anyString(),eq(1L),eq(10L),eq(20L))).thenReturn(1);
        when(jdbc.queryForMap(anyString(),eq(1L),eq(10L),eq(20L))).thenReturn(Map.of("deleted",1));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.delete(7L,10L,20L,true,"删除空目录"));
        verify(audit).append(any());
        verify(permissions,never()).hasAnyPermissions(7L,"dcc:project-code:update");
    }
    @ParameterizedTest @ValueSource(strings={"QMS","GENERAL"})
    void viewAndOtherLibraryEditCannotWrite(String scope) {
        project.setLibraryScope(scope);
        when(permissions.hasAnyPermissions(7L,"dcc:library:"+scope.toLowerCase(Locale.ROOT)+":view")).thenReturn(true);
        when(permissions.hasAnyPermissions(7L,"dcc:library:"+(scope.equals("QMS")?"general":"qms")+":edit")).thenReturn(true);
        assertThrows(RuntimeException.class,()->service.save(7L,10L,input()));
        assertThrows(RuntimeException.class,()->service.delete(7L,10L,20L,true,"拒绝删除"));
        verifyNoInteractions(folders,audit,jdbc);
    }
    @Test void crossTenantAndOrdinaryProjectStillDenied() {
        project.setLibraryScope("QMS");project.setTenantId(2L);
        when(permissions.hasAnyPermissions(7L,"dcc:library:qms:edit")).thenReturn(true);
        assertThrows(RuntimeException.class,()->service.save(7L,10L,input()));
        project.setTenantId(1L);project.setLibraryScope("PROJECT");
        assertThrows(RuntimeException.class,()->service.save(7L,10L,input()));
        verifyNoInteractions(folders,audit,jdbc);
    }
    @Test void formalProjectLeaderMaintainsFoldersWithoutGlobalMenuPermission() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""),
                DccProjectFolderDO.class);
        project.setProjectLeaderUserId(7L);
        var rules = mock(DccProjectAccessRuleMapper.class);
        ReflectionTestUtils.setField(access,"accessRuleMapper",rules);
        var owner = new DccProjectAccessRuleDO();owner.setTenantId(1L);owner.setSubjectType("USER");
        owner.setSubjectId(7L);owner.setAccessLevel("OWNER");
        when(rules.selectActiveRules(eq(10L),any())).thenReturn(List.of(owner));
        when(permissions.getUserRoleIdListByUserId(7L)).thenReturn(Set.of());
        var row = new DccProjectFolderDO();row.setId(20L);row.setTenantId(1L);row.setProjectCodeId(10L);row.setActive(true);
        when(folders.listByProjectForUpdate(10L)).thenReturn(List.of());
        when(folders.insert(any(DccProjectFolderDO.class))).thenAnswer(call -> {call.<DccProjectFolderDO>getArgument(0).setId(20L);return 1;});
        when(folders.selectById(20L)).thenReturn(row);
        assertSame(row,service.save(7L,10L,input()));
        row.setParentId(0L);row.setName("目录");
        when(folders.listByProjectForUpdate(10L)).thenReturn(List.of(row));
        when(folders.update(isNull(),any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);
        assertSame(row,service.save(7L,10L,new DccProjectFolderMaintenanceService.Save(20L,0L,"改名",0,"负责人编辑目录")));
        when(jdbc.queryForList(anyString(),eq(Long.class),eq(1L),eq(10L),eq(20L)))
                .thenReturn(List.of(20L),List.of(),List.of(),List.of());
        when(folders.selectByIdForUpdate(10L,20L)).thenReturn(row);
        when(jdbc.update(anyString(),eq(1L),eq(10L),eq(20L))).thenReturn(1);
        when(jdbc.queryForMap(anyString(),eq(1L),eq(10L),eq(20L))).thenReturn(Map.of("deleted",1));
        assertDoesNotThrow(()->service.delete(7L,10L,20L,true,"负责人删除空目录"));
        verify(audit,times(3)).append(any());
        verify(permissions,never()).hasAnyPermissions(7L,"dcc:project-code:update");
        users.getUser(7L).setStatus(1);
        assertThrows(RuntimeException.class,()->service.save(7L,10L,input()));
        verify(audit,times(3)).append(any());
    }
    @Test void editorCannotUseForeignParentOrFolderOrCreateCycle() {
        project.setLibraryScope("QMS");
        when(permissions.hasAnyPermissions(7L,"dcc:library:qms:edit")).thenReturn(true);
        var row = new DccProjectFolderDO();row.setId(20L);row.setTenantId(1L);row.setProjectCodeId(10L);
        row.setParentId(0L);row.setName("根目录");row.setActive(true);
        when(folders.listByProjectForUpdate(10L)).thenReturn(List.of(row));
        for (var input : List.of(
                new DccProjectFolderMaintenanceService.Save(null,99L,"目录",0,"跨库父级"),
                new DccProjectFolderMaintenanceService.Save(99L,0L,"目录",0,"跨库编辑"),
                new DccProjectFolderMaintenanceService.Save(20L,20L,"目录",0,"循环目录"),
                new DccProjectFolderMaintenanceService.Save(null,0L,"根目录",0,"重复目录"))) {
            assertThrows(RuntimeException.class,()->service.save(7L,10L,input));
        }
        verify(folders,never()).insert(any(DccProjectFolderDO.class));
        verifyNoInteractions(audit);
    }
    @Test void editorCannotDeleteForeignOrNonEmptyFolderOrSkipConfirmation() {
        project.setLibraryScope("GENERAL");
        when(permissions.hasAnyPermissions(7L,"dcc:library:general:edit")).thenReturn(true);
        assertThrows(RuntimeException.class,()->service.delete(7L,10L,20L,false,"未确认"));
        when(jdbc.queryForList(anyString(),eq(Long.class),eq(1L),eq(10L),eq(20L))).thenReturn(List.of());
        assertThrows(RuntimeException.class,()->service.delete(7L,10L,20L,true,"跨库目录"));
        var row = new DccProjectFolderDO();row.setId(20L);row.setActive(true);
        when(folders.selectByIdForUpdate(10L,20L)).thenReturn(row);
        when(jdbc.queryForList(anyString(),eq(Long.class),eq(1L),eq(10L),eq(20L)))
                .thenReturn(List.of(20L),List.of(21L));
        assertThrows(RuntimeException.class,()->service.delete(7L,10L,20L,true,"存在子目录"));
        verify(jdbc,never()).update(anyString(),eq(1L),eq(10L),eq(20L));
        verifyNoInteractions(audit);
    }
}
