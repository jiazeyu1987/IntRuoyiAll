package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.*;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccLibraryTreeService.Node;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectConfigurationAuditService;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.*;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class DccQmsFileMoveServiceTest {
    private final DriverManagerDataSource source = new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1");
    private final JdbcTemplate db = new JdbcTemplate(source);
    private final TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(source));
    private final DccLibraryMoveAccess moves = mock(DccLibraryMoveAccess.class);
    private final DccProjectAccessService access = mock(DccProjectAccessService.class);
    private final ElectronicSignatureService signatures = mock(ElectronicSignatureService.class);
    private final DccProjectFolderStorageService storage = mock(DccProjectFolderStorageService.class);
    private DccQmsFileMoveService service;

    @BeforeEach void prepare() {
        TenantContextHolder.setTenantId(1L);
        db.execute("CREATE TABLE dcc_controlled_file(id bigint, tenant_id bigint, master_id bigint, directory_id bigint, category_id bigint, file_type_taxonomy_id bigint, file_number varchar, file_name varchar, version_no varchar, dcc_project_code_id bigint, status varchar, controlled_time timestamp, activated_time timestamp, deleted int)");
        db.execute("CREATE TABLE dcc_controlled_file_master(id bigint,tenant_id bigint,dcc_project_code_id bigint,current_active_controlled_file_id bigint,directory_id bigint,category_id bigint,file_type_taxonomy_leaf_id bigint,deleted int)");
        db.execute("CREATE TABLE dcc_project_file_placement(tenant_id bigint,project_code_id bigint,controlled_file_id bigint,project_folder_id bigint,storage_directory_id bigint,deleted int)");
        db.execute("CREATE TABLE system_operate_log(tenant_id bigint,user_id bigint,user_type int,type varchar,sub_type varchar,biz_id bigint,action varchar,success int,extra varchar)");
        for (long id : List.of(101L,102L)) {
            db.update("INSERT INTO dcc_controlled_file VALUES(?,1,?,30,9,11,?,?,'A/1',10,'ACTIVE',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,0)",id,id+100,"N"+id,"文件"+id);
            db.update("INSERT INTO dcc_controlled_file_master VALUES(?,1,10,?,30,9,11,0)",id+100,id);
            db.update("INSERT INTO dcc_project_file_placement VALUES(1,10,?,2,30,0)",id);
        }
        var projects = mock(DccProjectCodeMapper.class);
        var project = DccProjectCodeDO.builder().id(10L).status("ENABLE").libraryScope("QMS").build();
        project.setTenantId(1L);
        when(projects.selectByIdForUpdate(10L)).thenReturn(project);
        var folders = mock(DccFolderTemplateService.class);
        var tree = mock(DccLibraryTreeService.class);
        when(tree.lockLibraries(1L)).thenReturn(List.of(10L,20L));
        when(tree.lockNodes(1L)).thenReturn(Map.of(
            2L,new Node(2L,0L,"甲","QMS",10L,false,2),3L,new Node(3L,0L,"乙","QMS",10L,false,0),
            4L,new Node(4L,0L,"通用","GENERAL",20L,true,0),5L,new Node(5L,0L,"历史","ARCHIVE",10L,false,0)));
        var general = DccProjectCodeDO.builder().id(20L).status("ENABLE").libraryScope("GENERAL").build();
        general.setTenantId(1L);
        when(projects.selectByIdForUpdate(20L)).thenReturn(general);
        var dest = new DccProjectFolderDO();
        dest.setId(4L);
        when(folders.requireProjectFolderForUpdate(20L,4L)).thenReturn(dest);
        when(storage.resolveLibraryMove(7L,general,dest,9L,11L)).thenReturn(new DccDerivedUploadStorage(1L,7L,20L,4L,9L,2L,29L,32L,false));
        db.execute("CREATE TABLE dcc_controlled_file_name_claim(master_id bigint,tenant_id bigint,dcc_project_code_id bigint,deleted int)");
        db.update("INSERT INTO dcc_controlled_file_name_claim VALUES(201,1,10,0),(202,1,10,0)");
        var target = new DccProjectFolderDO();
        target.setId(3L);
        when(folders.requireProjectFolderForUpdate(10L,3L)).thenReturn(target);
        when(storage.resolveLibraryMove(7L,project,target,9L,11L)).thenReturn(new DccDerivedUploadStorage(1L,7L,10L,3L,9L,1L,29L,31L,false));
        var adapter = new DccFolderSignature();
        when(signatures.sign(any())).thenAnswer(inv -> {
            ElectronicSignatureCommand c = inv.getArgument(0);
            assertEquals("MOVE_FILES",c.actionCode());
            var snapshot = adapter.loadAndAuthorize(new SignatureSubjectCommand(7L,c.moduleCode(),c.actionCode(),c.subjectType(),
                    c.subjectId(),c.expectedSubjectVersion(),c.reason()));
            assertFalse(snapshot.canonicalContentJson().contains("test-pin"));
            if (!"test-pin".equals(c.credential())) throw new ServiceException(400,"签名失败");
            return new ElectronicSignatureResult(42L,"VALID",java.time.LocalDateTime.now(),null,
                    "time",c.expectedSubjectVersion(),"content","evidence","algorithm","key");
        });
        service = new DccQmsFileMoveService(projects,access,moves,folders,tree,storage,
                new DccProjectConfigurationAuditService(),db,adapter,signatures);
    }

    @AfterEach void clear() { TenantContextHolder.clear(); }

    private void move(String pin) {
        tx.executeWithoutResult(status -> service.move(7L,
                new DccQmsFileMoveService.Move(2L,3L,"QMS","QMS",List.of(101L,102L),"整理",pin)));
    }

    @Test void movesOnlySelectedVersionsAndLogsOnce() {
        move("test-pin");
        verify(access).assertProjectEditorOrOwner(7L,10L);
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_project_file_placement WHERE project_folder_id=3 AND storage_directory_id=31",Integer.class));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file WHERE directory_id=31 AND version_no='A/1'",Integer.class));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_master WHERE directory_id=31",Integer.class));
        var log = db.queryForObject("SELECT extra FROM system_operate_log",String.class);
        assertTrue(log.contains("N101") && log.contains("N102") && log.contains("signatureId"));
        assertFalse(log.contains("test-pin"));
        assertThrows(ServiceException.class,()->move("test-pin"));
    }

    @Test void missingRoleMissingEditAndInvalidPinCannotMove() {
        doThrow(new ServiceException(403,"无权限")).doNothing().when(moves).require(7L,"QMS","QMS");
        assertThrows(ServiceException.class,()->move("test-pin"));
        doThrow(new ServiceException(403,"无权编辑")).doNothing().when(access).assertProjectEditorOrOwner(7L,10L);
        assertThrows(ServiceException.class,()->move("test-pin"));
        assertThrows(ServiceException.class,()->move(""));
        verifyNoInteractions(signatures);
        assertThrows(ServiceException.class,()->move("wrong"));
        verifyNoInteractions(storage);
        assertUnchanged();
    }

    @Test void staleSelectionRejectsWholeBatchBeforeSigning() {
        db.update("UPDATE dcc_controlled_file SET status='OBSOLETE' WHERE id=102");
        assertThrows(ServiceException.class,()->move("test-pin"));
        verifyNoInteractions(signatures);
        assertUnchanged();
    }

    @Test void secondFileWriteFailureRollsBackFirst() {
        db.execute("ALTER TABLE dcc_controlled_file ADD CONSTRAINT second_locked CHECK (id<>102 OR directory_id=30)");
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->move("test-pin"));
        assertUnchanged();
    }

    private void transfer(long from, long to, String source, String target) {
        tx.executeWithoutResult(status -> service.move(7L,new DccQmsFileMoveService.Move(
                from,to,source,target,List.of(101L,102L),"移库","test-pin")));
        verify(moves,atLeastOnce()).require(7L,source,target);
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_project_file_placement WHERE project_folder_id=?",Integer.class,to));
    }

    @Test void archivingHidesOriginalPlacementAndWorksAtRootAndInChild() {
        db.execute("CREATE TABLE dcc_project_folder(id bigint,tenant_id bigint,project_code_id bigint,deleted int,active int,in_archive int)");
        db.update("INSERT INTO dcc_project_folder VALUES(2,1,10,0,1,0),(5,1,20,0,1,1)");
        db.execute("ALTER TABLE dcc_controlled_file ADD superseded_by_file_id bigint");
        var query = DccArchiveAccessService.ARCHIVE_FILES+"?";
        assertTrue(db.queryForList(query, Long.class,1L).isEmpty());
        transfer(2,0,"QMS","ARCHIVE");
        assertEquals(2,db.queryForList(query,Long.class,1L).size());
        transfer(0,5,"ARCHIVE","ARCHIVE");
        assertEquals(2,db.queryForList(query,Long.class,1L).size());
        assertTrue(db.queryForList(query,Long.class,2L).isEmpty());
        transfer(5,3,"ARCHIVE","QMS");
        assertTrue(db.queryForList(query,Long.class,1L).isEmpty());
    }

    @Test void rootAndChildArchiveDoNotObsoleteOrChangeOwnership() {
        transfer(2,0,"QMS","ARCHIVE");
        transfer(0,5,"ARCHIVE","ARCHIVE");
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file WHERE status='ACTIVE' AND directory_id=30 AND dcc_project_code_id=10", Integer.class));
        transfer(5,4,"ARCHIVE","GENERAL");
        transfer(4,3,"GENERAL","QMS");
        transfer(3,4,"QMS","GENERAL");
        for (var table:List.of("dcc_controlled_file","dcc_controlled_file_master","dcc_controlled_file_name_claim"))
            assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE dcc_project_code_id=20",Integer.class));
        transfer(4,0,"GENERAL","ARCHIVE");
        transfer(0,3,"ARCHIVE","QMS");
    }

    @Test void restoringFolderRealignsOnlyIndividuallyArchivedFiles() {
        db.execute("CREATE TABLE dcc_project_folder_storage_mapping(tenant_id bigint,project_folder_id bigint,storage_directory_id bigint,deleted int)");
        db.update("INSERT INTO dcc_project_folder_storage_mapping VALUES(1,2,30,0),(1,5,31,0)");
        db.update("UPDATE dcc_project_file_placement SET project_folder_id=5 WHERE controlled_file_id=101");
        var mappings = spy(new DccProjectFolderStorageService());
        var projects = mock(DccProjectCodeMapper.class);
        var folders = mock(DccProjectFolderMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(mappings,"projects",projects);
        org.springframework.test.util.ReflectionTestUtils.setField(mappings,"folders",folders);
        org.springframework.test.util.ReflectionTestUtils.setField(mappings,"db",db);
        var project = DccProjectCodeDO.builder().id(10L).libraryScope("QMS").build();
        var folder = new DccProjectFolderDO();
        folder.setId(5L);
        when(projects.selectByIdForUpdate(10L)).thenReturn(project);
        when(folders.selectByIdForUpdate(10L,5L)).thenReturn(folder);
        doReturn(new DccDerivedUploadStorage(1L,7L,10L,5L,9L,2L,29L,31L,false))
                .when(mappings).resolveLibraryMove(7L,project,folder,9L,11L);
        tx.executeWithoutResult(status -> mappings.restoreArchivePlacements(7L,10L,Set.of(2L,5L)));
        assertEquals(List.of(31L,30L),db.queryForList("SELECT storage_directory_id FROM dcc_project_file_placement ORDER BY controlled_file_id",Long.class));
        for (var table:List.of("dcc_controlled_file","dcc_controlled_file_master"))
            assertEquals(List.of(31L,30L),db.queryForList("SELECT directory_id FROM "+table+" ORDER BY id",Long.class));
    }

    @Test void rejectDisguisedDestinationAndSplitVersions() {
        assertThrows(ServiceException.class,()->transfer(2,4,"QMS","QMS"));
        verifyNoInteractions(signatures);
        db.update("INSERT INTO dcc_controlled_file(id,master_id,tenant_id,deleted) VALUES(90,202,1,0)");
        assertThrows(ServiceException.class,()->transfer(2,4,"QMS","GENERAL"));
        assertUnchanged();
    }

    private void assertUnchanged() {
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_project_file_placement WHERE project_folder_id=2 AND storage_directory_id=30",Integer.class));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file WHERE directory_id=30",Integer.class));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_master WHERE directory_id=30",Integer.class));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM system_operate_log",Integer.class));
    }
}
