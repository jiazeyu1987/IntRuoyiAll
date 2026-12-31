package cn.iocoder.yudao.module.dcc.service.file;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.Kind;

import cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.dcc.controller.admin.file.DccControlledFileController;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderAccessService;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccQmsFolderDownloadGrantVO.*;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderDownloadGrantService;
import cn.iocoder.yudao.module.dcc.enums.DccAccessTypeEnum;
import cn.iocoder.yudao.module.dcc.service.directory.DccDirectoryAccessPermissionService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.*;
import org.springframework.http.converter.json.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Actual C browser controller/query/count/page/Mapper and application Jackson -> D loader contract fixture. */
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:dcc_project_browser_scope;MODE=MYSQL;DATABASE_TO_UPPER=false;NON_KEYWORDS=value;")
class DccProjectBrowserScopeIntegrationTest extends BaseDbUnitTest {
    @Resource javax.sql.DataSource dataSource;
    @Resource DccControlledFileSelectorMapper selectors;
    @Resource DccProjectBrowserMapper browser;
    @Resource DccQmsFolderDownloadGrantMapper grantMapper;
    @Resource DccControlledFileMapper files;
    @Resource DccControlledFileMasterMapper masters;
    JdbcTemplate jdbc;MockMvc mvc;com.fasterxml.jackson.databind.ObjectMapper json;
    DccControlledFileQueryServiceImpl query;
    DccControlledFileAssignmentScopeService scope;
    cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService projects;
    @BeforeEach void fixture() throws Exception {
        jdbc=new JdbcTemplate(dataSource);try(var connection=dataSource.getConnection()){assertTrue(connection.getMetaData().getURL().startsWith("jdbc:h2:mem:"));}
        jdbc.execute("CREATE TABLE IF NOT EXISTS ACT_RU_TASK(PROC_INST_ID_ VARCHAR(64),TASK_DEF_KEY_ VARCHAR(255),ASSIGNEE_ VARCHAR(255),TENANT_ID_ VARCHAR(255))");
        TenantContextHolder.setTenantId(1L);var login=new LoginUser();login.setId(99L);login.setTenantId(1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login,null,List.of()));
        jdbc.update("DELETE FROM dcc_project_file_placement");
        jdbc.update("INSERT INTO dcc_project_code(id,tenant_id,project_name,project_code,status) VALUES(5,1,'正式来源项目','P5','ENABLE'),(6,1,'跨项目','P6','ENABLE')");
        jdbc.update("INSERT INTO dcc_file_directory(id,tenant_id,code,name) VALUES(5,1,'NAS5','NAS目录'),(6,1,'NAS6','无权目录')");
        jdbc.update("INSERT INTO dcc_project_folder(id,tenant_id,project_code_id,parent_id,name,sort_order,active,source_template_id,source_node_key,deleted) VALUES(500,1,5,0,'逻辑文件夹',0,TRUE,1,'mapped500',0),(501,1,6,0,'其他逻辑文件夹',0,TRUE,1,'mapped501',0)");
        master(10,5,20L,21L);file(20,10,5,5,"A/1","ACTIVE");file(21,10,5,5,"A/2","CONTROLLED_PENDING_EFFECTIVE");file(24,10,5,5,"A/2-1","WORKING");
        jdbc.update("UPDATE dcc_controlled_file SET predecessor_controlled_file_id=21 WHERE id=24");
        jdbc.update("INSERT INTO dcc_controlled_file_checkout(id,tenant_id,master_id,base_iteration_id,actor_id,reason,status,checkin_iteration_id) VALUES(240,1,10,21,99,'test checkin','CHECKED_IN',24)");
        master(11,6,null,22L);file(22,11,6,5,"B/1","CONTROLLED_PENDING_EFFECTIVE");
        master(12,5,9007199254740993L,9007199254740993L);file(9007199254740993L,12,5,5,"A/1","ACTIVE");
        master(13,6,25L,25L);file(25,13,6,6,"A/1","ACTIVE");
        jdbc.update("INSERT INTO dcc_project_file_placement(id,tenant_id,project_code_id,project_folder_id,controlled_file_id,storage_directory_id) VALUES(1,1,5,500,21,5),(2,1,6,501,22,5)");
        query=new DccControlledFileQueryServiceImpl();
        // Isolate only external policy/storage ports; the Query implementation and SQL are real.
        for(var field:DccControlledFileQueryServiceImpl.class.getDeclaredFields())if(!Modifier.isStatic(field.getModifiers()) && field.getAnnotation(Resource.class)!=null)
            ReflectionTestUtils.setField(query,field.getName(),mock(field.getType()));
        ReflectionTestUtils.setField(query,"selectorMapper",selectors);ReflectionTestUtils.setField(query,"projectBrowserMapper",browser);ReflectionTestUtils.setField(query,"versionPolicy",DccControlledFileVersionPolicy.defaultPolicy());
        ReflectionTestUtils.setField(query,"controlledFileMasterMapper",masters);
        var permissions=mock(DccDirectoryAccessPermissionService.class);
        when(permissions.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.QUERY)).thenReturn(Set.of(5L));
        when(permissions.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        ReflectionTestUtils.setField(query,"directoryAccessPermissionService",permissions);
        scope=mock(DccControlledFileAssignmentScopeService.class);when(scope.isWithinAssignedFileScope(eq(99L),anyLong())).thenReturn(true);
        when(scope.resolveActiveAssignedControlledFileIds(99L)).thenReturn(null);
        ReflectionTestUtils.setField(query,"assignmentScopeService",scope);
        projects=mock(cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService.class);
        when(projects.listReadableProjectIds(99L)).thenReturn(List.of(5L,6L));
        ReflectionTestUtils.setField(query,"projectAccessService",projects);
        var sqlAuthorization=new DccBrowserSqlAuthorization();
        ReflectionTestUtils.setField(sqlAuthorization,"categories",ReflectionTestUtils.getField(query,"permissionSupport"));
        var archive=mock(DccArchiveAccessService.class);when(archive.canQuery(99L)).thenReturn(true);when(archive.canRead(eq(99L),any())).thenAnswer(invocation->DccArchiveAccessService.isArchived(invocation.getArgument(1)));
        ReflectionTestUtils.setField(query,"archiveAccess",archive);ReflectionTestUtils.setField(sqlAuthorization,"archiveAccess",archive);
        ReflectionTestUtils.setField(sqlAuthorization,"matrix",ReflectionTestUtils.getField(query,"viewMatrixAccessService"));
        ReflectionTestUtils.setField(sqlAuthorization,"projects",projects);
        ReflectionTestUtils.setField(sqlAuthorization,"projectMapper",mock(cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper.class));
        ReflectionTestUtils.setField(sqlAuthorization,"directories",permissions);
        ReflectionTestUtils.setField(sqlAuthorization,"guard",ReflectionTestUtils.getField(query,"detailAuthorizationGuard"));
        // Workflow tasks remain an external port; the full browser count/page SQL is real.
        ReflectionTestUtils.setField(sqlAuthorization,"mapper",mock(DccProjectBrowserMapper.class));
        ReflectionTestUtils.setField(query,"browserSqlAuthorization",sqlAuthorization);

        var storage=mock(FileMapper.class);when(storage.selectById(501L)).thenReturn(FileDO.builder().id(501L).name("controlled.pdf").type("application/pdf").build());
        ReflectionTestUtils.setField(query,"fileMapper",storage);
        var settings=mock(DccControlledFileBrowserSettingsService.class);when(settings.getBlacklistedExtensionPatterns()).thenReturn(List.of());
        ReflectionTestUtils.setField(query,"browserSettingsService",settings);
        var controller=new DccControlledFileController();ReflectionTestUtils.setField(controller,"queryService",query);
        var configuration=new YudaoJacksonAutoConfiguration();var builder=new Jackson2ObjectMapperBuilder();
        configuration.ldtEpochMillisCustomizer().customize(builder);builder.modulesToInstall(configuration.timestampSupportModuleBean());json=builder.build();
        mvc=MockMvcBuilders.standaloneSetup(controller).setMessageConverters(new MappingJackson2HttpMessageConverter(json)).build();
    }
    @AfterEach void clear(){
        // A deliberately rejected MockMvc request must not keep its GET permission snapshot in the next test.
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        jdbc.update("DELETE FROM dcc_project_file_reference");
        jdbc.update("DELETE FROM dcc_project_file_placement");
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
    }
    @Test void projectBrowserReadsAssignmentAndProjectScopeOncePerRequestAndRechecksRevocation() throws Exception {
        var assigned=Set.of(20L,21L,24L,22L,9007199254740993L);
        when(scope.resolveActiveAssignedControlledFileIds(99L)).thenReturn(assigned);
        var first=page("GLOBAL",null,null,1,20);
        assertEquals(5,first.get("total").intValue());
        assertEquals(Set.of("20","21","24","22","9007199254740993"),new HashSet<>(first.get("list").findValuesAsText("id")));
        for(var row:first.get("list")){assertFalse(row.get("canPreview").booleanValue());assertFalse(row.get("canDownload").booleanValue());}
        verify(scope,times(1)).resolveActiveAssignedControlledFileIds(99L);
        verify(scope,never()).isWithinAssignedFileScope(eq(99L),anyLong());
        verify(projects,times(1)).listReadableProjectIds(99L);
        when(scope.resolveActiveAssignedControlledFileIds(99L)).thenReturn(Set.of());
        assertEquals(0,page("GLOBAL",null,null,1,20).get("total").intValue());
        verify(scope,times(2)).resolveActiveAssignedControlledFileIds(99L);
        verify(projects,times(2)).listReadableProjectIds(99L);
        when(scope.resolveActiveAssignedControlledFileIds(99L)).thenReturn(assigned);
        when(projects.listReadableProjectIds(99L)).thenReturn(List.of());
        assertEquals(0,page("GLOBAL",null,null,1,20).get("total").intValue());
        verify(scope,times(3)).resolveActiveAssignedControlledFileIds(99L);
        verify(projects,times(3)).listReadableProjectIds(99L);
    }
    @Test void projectFolderExcludesWorkingPendingReviewAndPendingEffectiveWhileGlobalPreservesThem() throws Exception {
        jdbc.update("INSERT INTO dcc_project_file_placement(id,tenant_id,project_code_id,project_folder_id,controlled_file_id,storage_directory_id) VALUES(3,1,5,500,20,5),(4,1,5,500,24,5)");
        file(26,10,5,5,"A/3","PENDING_MATRIX_REVIEW");
        jdbc.update("INSERT INTO dcc_project_file_placement(id,tenant_id,project_code_id,project_folder_id,controlled_file_id,storage_directory_id) VALUES(5,1,5,500,26,5)");
        var first=page("PROJECT_FOLDER","5","500",1,2);var second=page("PROJECT_FOLDER","5","500",2,2);
        assertEquals(1,first.get("total").intValue());assertEquals(1,second.get("total").intValue());
        var ids=new HashSet<String>();for(var row:first.get("list"))ids.add(row.get("id").textValue());for(var row:second.get("list"))ids.add(row.get("id").textValue());
        assertEquals(Set.of("20"),ids);
        for(var row:first.get("list")){assertEquals("500",row.get("projectFolderId").textValue());assertFalse(row.get("canPreview").booleanValue());}
        var global=page("GLOBAL",null,null,1,20);assertEquals(6,global.get("total").intValue());
        assertTrue(global.get("list").findValuesAsText("id").contains("9007199254740993"));
        assertEquals(0,page("PROJECT_FOLDER","5","5",1,20).get("total").intValue());
        assertEquals(0,page("PROJECT_FOLDER","6","500",1,20).get("total").intValue());
    }
    @Test void tenantAndNamePermissionApplyBeforeCount() throws Exception {
        jdbc.update("UPDATE dcc_controlled_file SET tenant_id=2 WHERE id=22");
        var all=new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO();all.setLatestVersionOnly(false);
        assertEquals(5,browser.selectCandidates(1L,all).size());
        var page=page("GLOBAL",null,null,1,20);assertEquals(4,page.get("total").intValue());
        assertFalse(page.get("list").findValuesAsText("id").contains("22"));
        assertFalse(page.get("list").findValuesAsText("id").contains("25"));
    }
    @Test void globalPagesExcludeWithdrawnApplicationsAndUncommittedDrafts() throws Exception {
        file(26,10,5,5,"A/3","WITHDRAWN");
        jdbc.update("UPDATE dcc_controlled_file SET controlled_time=NULL WHERE id=26");
        file(27,10,5,5,"A/2-2","WORKING");
        jdbc.update("UPDATE dcc_controlled_file SET predecessor_controlled_file_id=21 WHERE id=27");
        var all=page("GLOBAL",null,null,1,20);
        assertEquals(5,all.get("total").intValue());
        assertFalse(all.get("list").findValuesAsText("id").contains("26"));
        assertFalse(all.get("list").findValuesAsText("id").contains("27"));
        assertEquals("24",filteredPage("GLOBAL",null,null,false,"WORKING",1,20).get("list").get(0).get("id").textValue());
        jdbc.update("UPDATE dcc_controlled_file_checkout SET tenant_id=2 WHERE id=240");
        assertEquals(0,filteredPage("GLOBAL",null,null,false,"WORKING",1,20).get("total").intValue());
    }
    @Test void explicitStatusAndLatestFiltersAreSeparateFromSelectorScope() throws Exception {
        jdbc.update("INSERT INTO dcc_project_file_placement(id,tenant_id,project_code_id,project_folder_id,controlled_file_id,storage_directory_id) VALUES(3,1,5,500,20,5)");
        var working=mvc.perform(get("/dcc/controlled-files/browser-page").param("browserScope","GLOBAL").param("status","WORKING")).andReturn();
        var body=json.readTree(working.getResponse().getContentAsString(StandardCharsets.UTF_8));assertEquals(0,body.get("code").intValue());
        assertEquals(1,body.get("data").get("total").intValue());assertEquals("24",body.get("data").get("list").get(0).get("id").textValue());
        var latest=mvc.perform(get("/dcc/controlled-files/browser-page").param("browserScope","PROJECT_FOLDER").param("dccProjectCodeId","5").param("projectFolderId","500").param("latestVersionOnly","true")).andReturn();
        var projected=json.readTree(latest.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("data");assertEquals(1,projected.get("total").intValue());assertEquals("20",projected.get("list").get(0).get("id").textValue());
        assertEquals("21",projected.get("list").get(0).get("latestControlledFileId").textValue());
        assertEquals("20",projected.get("list").get(0).get("currentActiveControlledFileId").textValue());
        assertThrows(jakarta.servlet.ServletException.class,()->mvc.perform(get("/dcc/controlled-files/browser-page").param("browserScope","GLOBAL").param("selectorScope","GLOBAL")));
    }
    @Test void currentPointerToObsoleteNeverReturnsHistoricalRowOrFallsBackToEarlierActive() throws Exception {
        jdbc.update("UPDATE dcc_controlled_file SET status='OBSOLETE',obsoleted_time=CURRENT_TIMESTAMP,activated_time=CURRENT_TIMESTAMP WHERE id=21");
        jdbc.update("UPDATE dcc_controlled_file_master SET current_active_controlled_file_id=21 WHERE id=10");
        var permissions=mock(DccDirectoryAccessPermissionService.class);when(permissions.hasDirectoryManagementPermission(99L)).thenReturn(true);
        // Only grant the existing explicit obsolete visibility permission to this fixture actor.
        // Name-only Query's real obsolete rule is exercised via formal category permission; no historical default injection.
        var controllerField=mvc.getDispatcherServlet().getWebApplicationContext().getBean(DccControlledFileController.class);
        var query=(DccControlledFileQueryServiceImpl)ReflectionTestUtils.getField(controllerField,"queryService");
        ReflectionTestUtils.setField(query,"directoryAccessPermissionService",permissions);
        var categories=mock(DccControlledFileCategoryPermissionSupport.class);
        when(categories.hasFilePermission(any(),eq(99L),eq(cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum.OBSOLETE))).thenReturn(true);
        ReflectionTestUtils.setField(query,"permissionSupport",categories);
        var latest=filteredPage("GLOBAL",null,null,true,null,1,20);
        assertFalse(latest.get("list").findValuesAsText("id").contains("21"));assertFalse(latest.get("list").findValuesAsText("id").contains("20"));
        assertEquals(21L,jdbc.queryForObject("SELECT latest_controlled_file_id FROM dcc_controlled_file_master WHERE id=10",Long.class));
        var history=filteredPage("PROJECT_FOLDER","5","500",false,"OBSOLETE",1,20);
        assertEquals(1,history.get("total").intValue());assertEquals("21",history.get("list").get(0).get("id").textValue());
    }
    @Test void retiredRevisionLeavesNormalBrowserAndIsFoundByCrossLibraryArchiveFolder() throws Exception {
        jdbc.update("UPDATE dcc_controlled_file SET status='OBSOLETE',superseded_by_file_id=20 WHERE id=21");
        jdbc.update("UPDATE dcc_project_folder SET in_archive=1 WHERE id=501");
        for (long target : List.of(0L,501L)) {
            jdbc.update("UPDATE dcc_project_file_placement SET project_folder_id=? WHERE controlled_file_id=21", target);
            assertFalse(filteredPage("GLOBAL",null,null,false,"OBSOLETE",1,20)
                    .get("list").findValuesAsText("id").contains("21"));
            assertEquals(target == 501L, jdbc.queryForList(DccArchiveAccessService.ARCHIVE_FILES +
                    "1 AND d.id=501",Long.class).contains(21L));
        }
    }
    @Test void candidateCountAndPagedRowsExcludeNoncontrolledCurrentPointersUsingTheSameSql() throws Exception {
        jdbc.update("UPDATE dcc_controlled_file SET controlled_time=NULL WHERE id=20");
        var req=new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO();req.setLatestVersionOnly(true);
        var candidates=browser.selectCandidates(1L,req);assertFalse(candidates.stream().anyMatch(f->f.getId()==21L));
        var ids=List.of(20L,21L,22L,25L,9007199254740993L);
        assertEquals(2,browser.countAuthorized(1L,req,ids));assertEquals(2,browser.selectAuthorizedPage(1L,req,ids,2,0).size());
        assertEquals(0,browser.selectAuthorizedPage(1L,req,ids,2,2).size());
        var first=filteredPage("GLOBAL",null,null,true,null,1,1);var second=filteredPage("GLOBAL",null,null,true,null,2,1);
        assertEquals(1,first.get("total").intValue());assertEquals(1,second.get("total").intValue());
        assertEquals("9007199254740993",first.get("list").get(0).get("id").textValue());assertTrue(second.get("list").isEmpty());
        assertEquals(0,filteredPage("PROJECT_FOLDER","5","500",true,null,1,10).get("total").intValue());
        assertEquals(0,filteredPage("PROJECT_FOLDER","5","500",false,null,1,10).get("total").intValue());
    }
    @Test void folderHistoryRequiresBothControlledAndActivatedFactsEvenWithExplicitStatus() throws Exception {
        jdbc.update("INSERT INTO dcc_project_file_placement(id,tenant_id,project_code_id,project_folder_id,controlled_file_id,storage_directory_id) VALUES(3,1,5,500,20,5)");
        assertEquals(1,filteredPage("PROJECT_FOLDER","5","500",false,"ACTIVE",1,20).get("total").intValue());
        jdbc.update("UPDATE dcc_controlled_file SET status='SUPERSEDED' WHERE id=20");
        assertEquals(1,filteredPage("PROJECT_FOLDER","5","500",false,"SUPERSEDED",1,20).get("total").intValue());
        jdbc.update("UPDATE dcc_controlled_file SET activated_time=NULL WHERE id=20");
        assertEquals(0,filteredPage("PROJECT_FOLDER","5","500",false,"SUPERSEDED",1,20).get("total").intValue());
        assertEquals(0,filteredPage("PROJECT_FOLDER","5","500",false,"WORKING",1,20).get("total").intValue());
        assertEquals(0,filteredPage("PROJECT_FOLDER","5","500",false,"CONTROLLED_PENDING_EFFECTIVE",1,20).get("total").intValue());
    }
    @Test void globalHistoricalCountAndPagesExcludeSupersededWorkingCopiesButKeepControlledVersions() throws Exception {
        jdbc.update("UPDATE dcc_controlled_file SET status='SUPERSEDED' WHERE id IN (20,9007199254740993)");
        file(26,10,5,5,"A/1-1","SUPERSEDED");file(27,10,5,5,"A/2-2","SUPERSEDED");
        jdbc.update("UPDATE dcc_controlled_file SET controlled_time=NULL WHERE id IN (26,27)");
        var request=new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO();
        request.setBrowserScope("GLOBAL");request.setLatestVersionOnly(false);request.setStatus("SUPERSEDED");
        var authorized=List.of(20L,26L,27L,9007199254740993L);
        assertEquals(List.of(20L,9007199254740993L),browser.selectCandidates(1L,request).stream().map(DccControlledFileSelectorRecord::getId).toList());
        assertEquals(2,browser.countAuthorized(1L,request,authorized));
        assertEquals(List.of(20L),browser.selectAuthorizedPage(1L,request,authorized,1,0).stream().map(DccControlledFileSelectorRecord::getId).toList());
        assertEquals(List.of(9007199254740993L),browser.selectAuthorizedPage(1L,request,authorized,1,1).stream().map(DccControlledFileSelectorRecord::getId).toList());
        assertTrue(browser.selectAuthorizedPage(1L,request,authorized,1,2).isEmpty());
        var first=filteredPage("GLOBAL",null,null,false,"SUPERSEDED",1,1);
        var second=filteredPage("GLOBAL",null,null,false,"SUPERSEDED",2,1);
        var third=filteredPage("GLOBAL",null,null,false,"SUPERSEDED",3,1);
        assertEquals(2,first.get("total").intValue());assertEquals(2,second.get("total").intValue());assertEquals(2,third.get("total").intValue());
        assertEquals("20",first.get("list").get(0).get("id").textValue());
        assertEquals("9007199254740993",second.get("list").get(0).get("id").textValue());assertTrue(third.get("list").isEmpty());
        var all=page("GLOBAL",null,null,1,20);
        assertEquals(5,all.get("total").intValue());
        assertFalse(all.get("list").findValuesAsText("id").contains("26"));assertFalse(all.get("list").findValuesAsText("id").contains("27"));
        assertEquals("24",filteredPage("GLOBAL",null,null,false,"WORKING",1,20).get("list").get(0).get("id").textValue());
    }
    @Test void rejectedApplicationsStayStoredButNeverAppearAsBrowserRowsOrVersionOptions() throws Exception {
        file(26,10,5,5,"B/1","REJECTED");
        jdbc.update("UPDATE dcc_controlled_file SET controlled_time=NULL,reject_reason='审核驳回' WHERE id=26");
        ReflectionTestUtils.setField(query,"controlledFileMapper",files);
        var request=new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO();
        request.setBrowserScope("GLOBAL");request.setLatestVersionOnly(false);
        var authorized=List.of(20L,21L,24L,26L,9007199254740993L);
        assertFalse(browser.selectCandidates(1L,request).stream().anyMatch(row->row.getId().equals(26L)));
        assertEquals(4,browser.countAuthorized(1L,request,authorized));
        assertFalse(browser.selectAuthorizedPage(1L,request,authorized,20,0).stream().anyMatch(row->row.getId().equals(26L)));
        var result=page("GLOBAL",null,null,1,20);
        assertEquals(5,result.get("total").intValue());
        assertFalse(result.get("list").findValuesAsText("id").contains("26"));
        for(var row:result.get("list"))
            assertFalse(row.get("versionHistory").findValuesAsText("id").contains("26"));
        assertEquals(0,filteredPage("GLOBAL",null,null,false,"REJECTED",1,20).get("total").intValue());
        assertTrue(result.get("list").findValuesAsText("id").contains("20"));
        var evidence=files.selectById(26L);
        assertEquals("REJECTED",evidence.getStatus());assertEquals("审核驳回",evidence.getRejectReason());
        var detail=(cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRespVO)
                ReflectionTestUtils.invokeMethod(query,"toNameOnlyResponseWithHistory",99L,files.selectById(20L),false,List.of(),new HashMap<Long,Boolean>());
        assertTrue(detail.getVersionHistory().stream().anyMatch(row->row.getId().equals(26L)));
    }
    @Test
    @org.springframework.test.context.jdbc.SqlMergeMode(org.springframework.test.context.jdbc.SqlMergeMode.MergeMode.MERGE)
    @org.springframework.test.context.jdbc.Sql(scripts = {"/sql/g49_project_application_notify_tables.sql", "/sql/qms_folder_download_grant.sql"},
            config = @org.springframework.test.context.jdbc.SqlConfig(encoding = "UTF-8"))
    void qmsFolderGrantsUseCurrentMembershipAndPlacementWithoutOpeningTheLibrary() {
        var grants = new DccQmsFolderDownloadGrantService();
        var roles = mock(cn.iocoder.yudao.module.system.api.permission.PermissionApi.class);
        when(roles.hasAnyRoles(99L, "doc_control")).thenReturn(true);
        ReflectionTestUtils.setField(grants, "mapper", grantMapper);
        ReflectionTestUtils.setField(grants, "signer", mock(cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccFolderSignature.class));
        ReflectionTestUtils.setField(grants, "permissionApi", roles);
        ReflectionTestUtils.setField(grants, "projectAccess", projects);
        ReflectionTestUtils.setField(grants, "supervisors", mock(cn.iocoder.yudao.module.system.service.dept.DeptSupervisorService.class));
        when(projects.hasProjectEditorOrOwner(99L, 5L)).thenReturn(true);
        var access = new DccQmsFolderAccessService();
        ReflectionTestUtils.setField(access, "mapper", grantMapper);
        ReflectionTestUtils.setField(access, "grants", grants);
        ReflectionTestUtils.setField(access, "projectAccess", projects);
        ReflectionTestUtils.setField(query, "qmsFolderAccess", access);
        jdbc.update("UPDATE dcc_project_code SET library_scope='QMS' WHERE id=5");
        var project = new cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO();
        project.setId(5L); project.setTenantId(1L); project.setLibraryScope("QMS"); project.setStatus("ENABLE");
        var mapper = (cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper)
                ReflectionTestUtils.getField(query, "projectCodeMapper");
        when(mapper.selectById(5L)).thenReturn(project);
        when(projects.listReadableProjectIds(100L)).thenReturn(List.of());
        jdbc.update("""
                INSERT INTO dcc_project_folder(id,tenant_id,project_code_id,parent_id,name,sort_order,active,source_template_id,source_node_key,deleted)
                VALUES(502,1,5,500,'授权',1,TRUE,1,'sub',0),(503,1,5,500,'同级',2,TRUE,1,'sibling',0)
                """);
        saveGrants(grants, 502L, List.of(7L), List.of());
        // Both this folder and its file placement are created after the parent grant.
        jdbc.update("""
                INSERT INTO dcc_project_folder(id,tenant_id,project_code_id,parent_id,name,sort_order,active,source_template_id,source_node_key,deleted)
                VALUES(504,1,5,502,'继承',1,TRUE,1,'child',0)
                """);
        jdbc.update("""
                INSERT INTO dcc_project_file_placement(id,tenant_id,project_code_id,project_folder_id,controlled_file_id,storage_directory_id)
                VALUES(3,1,5,504,20,5),(4,1,5,503,9007199254740993,5)
                """);
        assertEquals(List.of("7"), grants.get(Kind.DOWNLOAD, 504L).inheritedFrom().get(0).deptIds());
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> access.requireBrowse(100L, project));
        assertEquals(Set.of(502L,504L), access.scope(100L,5L).downloadIds());
        assertFalse(access.canRead(100L, files.selectById(20L)));
        assertFalse(access.canRead(100L, files.selectById(21L)));
        assertFalse(access.canRead(101L, files.selectById(20L)));
        var request = new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO();
        request.setDccProjectCodeId(5L); request.setBrowserScope("GLOBAL");
        request.setLatestVersionOnly(false); request.setPageNo(1); request.setPageSize(20);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> query.getControlledFileBrowserPage(100L, request));
        request.setBrowserScope("PROJECT_FOLDER"); request.setProjectFolderId(504L);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> query.getControlledFileBrowserPage(100L, request));
        when(projects.listReadableProjectIds(100L)).thenReturn(List.of(5L));
        var sql = (DccBrowserSqlAuthorization) ReflectionTestUtils.getField(query, "browserSqlAuthorization");
        ReflectionTestUtils.setField(sql, "qmsAccess", access);
        ReflectionTestUtils.setField(sql, "projectMapper", mapper);
        when(mapper.selectList()).thenReturn(List.of(project));
        var filePermissions = new DccControlledFileCategoryPermissionSupport();
        ReflectionTestUtils.setField(filePermissions, "projectAccessService", projects);
        ReflectionTestUtils.setField(filePermissions, "projectMapper", mapper);
        ReflectionTestUtils.setField(filePermissions, "qmsAccess", access);
        ReflectionTestUtils.setField(query, "permissionSupport", filePermissions);
        request.setBrowserScope("GLOBAL"); request.setProjectFolderId(null);
        var allowedPage = query.getControlledFileBrowserPage(100L,request);
        assertEquals(List.of(20L),allowedPage.getList().stream().map(row -> row.getId()).toList());
        assertEquals(1L,allowedPage.getTotal());
        request.setBrowserScope("PROJECT_FOLDER"); request.setProjectFolderId(503L);
        assertEquals(0L,query.getControlledFileBrowserPage(100L,request).getTotal());
        assertEquals(Set.of(502L,504L),access.browseIds(100L,5L));
        assertEquals(Set.of(500L,502L,504L),access.navigationIds(100L,5L,java.util.Map.of(500L,0L,502L,500L,504L,502L)));
        jdbc.update("INSERT INTO system_dept(id,tenant_id,parent_id,name,status,deleted) VALUES(10,1,7,'子',0,0),(11,1,10,'孙',0,0),(12,1,11,'组',0,0)");
        jdbc.update("UPDATE system_users SET dept_id=12 WHERE id=100");
        assertTrue(access.canRead(100L, files.selectById(20L)));
        jdbc.update("UPDATE system_dept SET parent_id=8 WHERE id=10");
        assertFalse(access.canRead(100L, files.selectById(20L)));
        jdbc.update("UPDATE system_dept SET parent_id=7 WHERE id=10");
        assertTrue(access.canRead(100L, files.selectById(20L)));
        jdbc.update("UPDATE system_users SET status=1 WHERE id=100");
        assertFalse(access.canRead(100L, files.selectById(20L)));
        jdbc.update("UPDATE system_users SET status=0 WHERE id=100");
        jdbc.update("UPDATE system_users SET dept_id=8 WHERE id=100");
        assertFalse(access.canRead(100L, files.selectById(20L)));
        saveGrants(grants, 502L, List.of(7L), List.of(100L));
        assertTrue(access.canRead(100L, files.selectById(20L)));
        jdbc.update("UPDATE dcc_project_file_placement SET storage_directory_id=6 WHERE id=3");
        assertFalse(access.canRead(100L, files.selectById(20L)));
        jdbc.update("UPDATE dcc_project_file_placement SET storage_directory_id=5,project_folder_id=503 WHERE id=3");
        assertFalse(access.canRead(100L, files.selectById(20L)));
        jdbc.update("UPDATE dcc_project_file_placement SET project_folder_id=504 WHERE id=3");
        saveGrants(grants, 502L, List.of(), List.of());
        assertFalse(access.canRead(100L, files.selectById(20L)));
        assertFalse(access.canBrowse(100L, files.selectById(20L)));
        var revision = grants.get(Kind.BROWSE, 504L).revision();
        var preview = grants.options(Kind.BROWSE, 504L, new Filter(new Save(List.of(),List.of(100L),revision,null),null,"",null,1,10,false));
        grants.save(Kind.BROWSE,504L,new Save(List.of(),List.of(100L),revision,preview.preview(),"test-pin"));
        assertTrue(access.canBrowse(100L, files.selectById(20L)));
        assertFalse(access.canRead(100L, files.selectById(20L)));
        assertEquals(Set.of(504L),access.browseIds(100L,5L));
        request.setProjectFolderId(504L);
        var browseOnly = query.getControlledFileBrowserPage(100L,request);
        assertEquals(1L,browseOnly.getTotal());
        assertNotEquals(Boolean.TRUE,browseOnly.getList().get(0).getCanDownloadOriginal());
        request.setProjectFolderId(500L);
        assertEquals(0L,query.getControlledFileBrowserPage(100L,request).getTotal());
        assertEquals(1, grants.history(Kind.BROWSE,504L,"","",1,10).list().size());
        assertTrue(grants.history(Kind.DOWNLOAD,504L,"","",1,10).list().isEmpty());
        when(projects.listReadableProjectIds(100L)).thenReturn(List.of());
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> query.getControlledFileBrowserPage(100L, request));
    }

    private void saveGrants(DccQmsFolderDownloadGrantService grants, long id, List<Long> depts, List<Long> users) {
        var revision = grants.get(Kind.DOWNLOAD, id).revision();
        var options = grants.options(Kind.DOWNLOAD, id, new Filter(new Save(depts, users, revision, null), null, "", null, 1, 10, false));
        Save save = new Save(depts, users, revision, options.preview(),"test-pin");
        grants.save(Kind.DOWNLOAD, id, save);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> grants.save(Kind.DOWNLOAD, id, save));
        var history = grants.history(Kind.DOWNLOAD, id, "文控测试", "", 1, 10);
        assertFalse(history.list().isEmpty(), () -> "operation rows " + grantMapper.history(Kind.DOWNLOAD, 1L, id));
        assertEquals(options.change(), history.list().get(0).change());
    }

    @Test void qmsOrdersAfterFilteringAndBeforePagingInBothBrowserScopes() {
        jdbc.update("UPDATE dcc_project_code SET library_scope='QMS' WHERE id=5");
        var project = new cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO();
        project.setId(5L); project.setTenantId(1L); project.setLibraryScope("QMS"); project.setStatus("ENABLE");
        var qmsAccess = (DccQmsFolderAccessService) ReflectionTestUtils.getField(query, "qmsFolderAccess");
        when(qmsAccess.requireBrowse(99L, project)).thenReturn(
                DccQmsFolderAccessService.Scope.EMPTY);
        var mapper = (cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper)
                ReflectionTestUtils.getField(query, "projectCodeMapper");
        when(mapper.selectById(5L)).thenReturn(project);
        for (long n : List.of(10L, 9L, 2L)) {
            long id = 110 - n;
            master(id,5,id,id);
            file(id,id,5,5,"A/0","ACTIVE");
            jdbc.update("UPDATE dcc_controlled_file SET file_number=? WHERE id=?", "INT/PD/7." + n,id);
            jdbc.update("INSERT INTO dcc_project_file_placement(id,tenant_id,project_code_id,project_folder_id,controlled_file_id,storage_directory_id) VALUES(?,1,5,500,?,5)",id,id);
        }
        file(109,108,5,5,"A/1","SUPERSEDED");
        jdbc.update("UPDATE dcc_controlled_file SET file_number='INT/PD/7.2',activated_time=controlled_time WHERE id=109");
        jdbc.update("INSERT INTO dcc_project_file_placement(id,tenant_id,project_code_id,project_folder_id,controlled_file_id,storage_directory_id) VALUES(109,1,5,500,109,5)");
        for (String browserScope : List.of("GLOBAL","PROJECT_FOLDER")) {
            var request = new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO();
            request.setDccProjectCodeId(5L); request.setBrowserScope(browserScope);
            if ("PROJECT_FOLDER".equals(browserScope)) request.setProjectFolderId(500L);
            request.setKeyword("INT/PD/7."); request.setLatestVersionOnly(true);
            request.setPageSize(2); request.setPageNo(1);
            var first = query.getControlledFileBrowserPage(99L,request);
            assertEquals(3L,first.getTotal());
            assertEquals(List.of(108L,101L),first.getList().stream().map(row->row.getId()).toList());
            request.setPageNo(2);
            assertEquals(100L,query.getControlledFileBrowserPage(99L,request).getList().get(0).getId());
            request.setLatestVersionOnly(false);
            var second = query.getControlledFileBrowserPage(99L,request);
            assertEquals(4L,second.getTotal());
            assertEquals(List.of(101L,100L),second.getList().stream().map(row->row.getId()).toList());
        }
    }

    @Test void globalExcludesOtherLibrariesButExplicitLibraryIdsRemainQueryable() {
        jdbc.update("UPDATE dcc_project_code SET library_scope='QMS' WHERE id=6");
        jdbc.update("INSERT INTO dcc_project_code(id,tenant_id,project_name,project_code,status,library_scope) VALUES(7,1,'通用库','G7','ENABLE','GENERAL')");
        master(14,7,26L,26L);file(26,14,7,5,"A/1","ACTIVE");
        var request=new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO();
        request.setBrowserScope("GLOBAL");request.setLatestVersionOnly(false);
        var permission=new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object>();permission.setParamAlias("permission");permission.apply("1=1");
        var expected=Set.of(20L,21L,24L,9007199254740993L);
        assertEquals(expected,new HashSet<>(browser.selectCandidates(1L,request).stream().map(DccControlledFileSelectorRecord::getId).toList()));
        assertEquals(4,browser.countScoped(1L,request,permission,null));
        var paged=new HashSet<Long>();
        for(int offset=0;offset<4;offset+=2)
            paged.addAll(browser.selectScopedPage(1L,request,permission,null,2,offset).stream().map(DccControlledFileSelectorRecord::getId).toList());
        assertEquals(expected,paged);
        assertTrue(browser.selectScopedPage(1L,request,permission,null,2,4).isEmpty());
        request.setLatestVersionOnly(true);
        assertEquals(2,browser.countScoped(1L,request,permission,null));
        assertEquals(Set.of(20L,9007199254740993L),new HashSet<>(browser.selectScopedPage(1L,request,permission,null,20,0).stream().map(DccControlledFileSelectorRecord::getId).toList()));
        request.setKeyword("Template25");
        assertEquals(0,browser.countScoped(1L,request,permission,null));
        assertTrue(browser.selectScopedPage(1L,request,permission,null,20,0).isEmpty());
        request.setKeyword(null);request.setLatestVersionOnly(false);
        for(long libraryId:List.of(6L,7L)) {
            request.setDccProjectCodeId(libraryId);
            var expectedIds=libraryId==6L?Set.of(22L,25L):Set.of(26L);
            assertEquals(expectedIds,new HashSet<>(browser.selectCandidates(1L,request).stream().map(DccControlledFileSelectorRecord::getId).toList()));
            assertEquals(expectedIds.size(),browser.countScoped(1L,request,permission,null));
            assertEquals(expectedIds,new HashSet<>(browser.selectScopedPage(1L,request,permission,null,20,0).stream().map(DccControlledFileSelectorRecord::getId).toList()));
        }
    }
    @Test void fixedReferenceUnionFiltersBeforeCountAndKeepsExactSourceIdentity() {
        jdbc.update("UPDATE dcc_project_code SET library_scope='QMS' WHERE id=6");
        jdbc.update("INSERT INTO dcc_project_file_reference(id,tenant_id,project_id,folder_id,master_id,selected_controlled_file_id,created_by) VALUES(101,1,5,500,13,25,99),(102,1,5,501,12,25,99),(103,2,5,500,13,25,99)");
        jdbc.update("INSERT INTO dcc_project_file_placement(id,tenant_id,project_code_id,project_folder_id,controlled_file_id,storage_directory_id) VALUES(3,1,5,500,20,5)");
        var request=new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO();
        request.setBrowserScope("PROJECT_FOLDER");request.setDccProjectCodeId(5L);request.setProjectFolderId(500L);request.setLatestVersionOnly(false);
        request.setListFilters("[{\"key\":\"projectCount\",\"operator\":\"contains\",\"value\":\"引\"}]");
        var permission=new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object>();permission.setParamAlias("permission");permission.eq("f.directory_id",5L);
        assertEquals(1,browser.countFolderUnion(1L,request,permission,null),"a reference cannot expose an unauthorized QMS file");
        permission.or().eq("f.id",25L);
        assertEquals(2,browser.countFolderUnion(1L,request,permission,null),"owned and authorized QMS reference union");
        var filters=cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.wrapper(request,DccBrowserListFilterSql.folderUnionFields());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(DISTINCT project_id) FROM dcc_project_file_reference WHERE tenant_id=1 AND master_id=13 AND selected_controlled_file_id=25",Integer.class));
        assertEquals(1,browser.countFolderUnion(1L,request,permission,filters));
        var rows=browser.selectFolderUnionPage(1L,request,permission,filters,1,0);
        assertEquals(1,rows.size());assertEquals(25L,rows.get(0).getId());assertEquals(101L,rows.get(0).getReferenceId());
        assertTrue(browser.selectFolderUnionPage(1L,request,permission,filters,1,1).isEmpty());
        jdbc.update("UPDATE dcc_project_file_reference SET master_id=12 WHERE id=101");
        assertEquals(0,browser.countFolderUnion(1L,request,permission,filters));
    }
    private com.fasterxml.jackson.databind.JsonNode filteredPage(String scope,String project,String folder,boolean latest,String status,int number,int size) throws Exception {
        var request=get("/dcc/controlled-files/browser-page").param("browserScope",scope).param("latestVersionOnly",String.valueOf(latest)).param("pageNo",number+"").param("pageSize",size+"");
        if(project!=null)request.param("dccProjectCodeId",project);if(folder!=null)request.param("projectFolderId",folder);if(status!=null)request.param("status",status);
        var result=mvc.perform(request).andReturn();assertEquals(200,result.getResponse().getStatus());var body=json.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));assertEquals(0,body.get("code").intValue());return body.get("data");
    }
    private com.fasterxml.jackson.databind.JsonNode page(String scope,String project,String folder,int number,int size) throws Exception {
        var request=get("/dcc/controlled-files/browser-page").param("browserScope",scope).param("latestVersionOnly","false").param("pageNo",String.valueOf(number)).param("pageSize",String.valueOf(size));
        if(project!=null)request.param("dccProjectCodeId",project);if(folder!=null)request.param("projectFolderId",folder);
        var result=mvc.perform(request).andReturn();assertEquals(200,result.getResponse().getStatus());
        var body=json.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));assertEquals(0,body.get("code").intValue());return body.get("data");
    }
    private void master(long id,long project,Long active,Long latest){jdbc.update("INSERT INTO dcc_controlled_file_master(id,tenant_id,category_id,directory_id,file_name,file_number,dcc_project_code_id,status,current_active_controlled_file_id,latest_controlled_file_id) VALUES(?,1,2,5,?,?,?,'ACTIVE_CHAIN',?,?)",id,"M"+id,"N"+id,project,active,latest);}
    private void file(long id,long master,long project,long directory,String version,String status){files.insert(DccControlledFileDO.builder().id(id).tenantId(1L).masterId(master).categoryId(2L)
            .directoryId(directory).dccProjectCodeId(project).sourceFileId(100L).originalFileId(100L).publishedFileId(501L)
            .title("Title"+id).fileName("Template"+id).sourceOriginalFileName("SOURCE-"+id+".pdf").fileNumber("N"+id).versionNo(version).status(status).requesterId(88L).submitterId(88L)
            .controlledTime("WORKING".equals(status)?null:LocalDateTime.of(2026,10,1,12,0)).activatedTime("ACTIVE".equals(status)?LocalDateTime.of(2026,10,1,12,1):null).build());}
}
