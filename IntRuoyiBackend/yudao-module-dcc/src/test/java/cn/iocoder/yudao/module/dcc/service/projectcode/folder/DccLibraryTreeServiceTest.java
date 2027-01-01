package cn.iocoder.yudao.module.dcc.service.projectcode.folder;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.service.file.DccArchiveAccessService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectConfigurationAuditService;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccLibraryTreeService.Change;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.*;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.UUID;
import cn.iocoder.yudao.module.dcc.service.file.DccLibraryMoveAccess;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class DccLibraryTreeServiceTest {
    final JdbcTemplate db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1"));
    final DccArchiveAccessService archive=mock(DccArchiveAccessService.class);
    final ElectronicSignatureService signatures=mock(ElectronicSignatureService.class);
    final DccFolderSignature adapter=new DccFolderSignature();
    final GxpAuditService audit=mock(GxpAuditService.class);
    final DccLibraryMoveAccess moveAccess=mock(DccLibraryMoveAccess.class);
    final cn.iocoder.yudao.module.dcc.service.file.DccProjectFolderStorageService storage=mock(cn.iocoder.yudao.module.dcc.service.file.DccProjectFolderStorageService.class);
    final DccLibraryTreeService service=new DccLibraryTreeService(db,null,mock(DccProjectFolderMaintenanceService.class),
            new DccProjectConfigurationAuditService(),mock(DccProjectAccessService.class),archive,signatures,adapter,audit,moveAccess,storage);
    final Change move=new Change("MOVE",2L,"ARCHIVE",0L,null,"整理","QMS / A","作废文件夹",1,1,"test-pin");

    @BeforeEach void init() {
        TenantContextHolder.setTenantId(1L);
        doThrow(new ServiceException(403,"无权移动")).when(moveAccess).require(eq(8L),anyString(),anyString());
        when(archive.canQuery(7L)).thenReturn(true);
        when(archive.canManageLibrary(7L)).thenReturn(true);
        db.execute("CREATE TABLE dcc_project_code(id bigint,tenant_id bigint,project_name varchar,library_scope varchar,status varchar,deleted int)");
        db.execute("INSERT INTO dcc_project_code VALUES(10,1,'QMS','QMS','ENABLE',0),(20,1,'通用','GENERAL','ENABLE',0)");
        db.execute("CREATE TABLE dcc_project_folder(id bigint,tenant_id bigint,project_code_id bigint,parent_id bigint,name varchar,in_archive int,sort_order int default 0,active int default 1,deleted int default 0)");
        db.execute("INSERT INTO dcc_project_folder(id,tenant_id,project_code_id,parent_id,name,in_archive) VALUES(1,1,10,0,'QMS',0),(2,1,10,1,'A',0),(3,1,10,2,'B',0),(4,1,20,0,'通用',0),(5,1,10,1,'空',0)");
        db.execute("CREATE TABLE dcc_project_file_placement(tenant_id bigint,controlled_file_id bigint,project_folder_id bigint,deleted int)");
        db.execute("INSERT INTO dcc_project_file_placement VALUES(1,90,3,0)");
        db.execute("ALTER TABLE dcc_project_file_placement ADD project_code_id bigint DEFAULT 10");
        db.execute("CREATE TABLE dcc_controlled_file(id bigint,tenant_id bigint,status varchar,deleted int)");
        db.execute("INSERT INTO dcc_controlled_file VALUES(90,1,'ACTIVE',0)");
        db.execute("ALTER TABLE dcc_controlled_file ADD superseded_by_file_id bigint");
        db.execute("CREATE TABLE dcc_project_file_reference(id bigint,tenant_id bigint,folder_id bigint)");
        db.execute("CREATE TABLE system_user_role(user_id bigint,tenant_id bigint,role_id bigint,deleted int)");
        db.execute("CREATE TABLE system_role(id bigint,tenant_id bigint,code varchar,deleted int,status int)");
        when(signatures.sign(any())).thenAnswer(inv -> {
            ElectronicSignatureCommand c=inv.getArgument(0);
            var snapshot=adapter.loadAndAuthorize(new SignatureSubjectCommand(7L,c.moduleCode(),c.actionCode(),c.subjectType(),
                    c.subjectId(),c.expectedSubjectVersion(),c.reason()));
            assertFalse(snapshot.canonicalContentJson().contains("test-pin"));
            if (!"test-pin".equals(c.credential())) throw new ServiceException(400,"签名失败");
            return new ElectronicSignatureResult(42L, "VALID", java.time.LocalDateTime.now(), null,
                    "time", c.expectedSubjectVersion(), "content", "evidence", "algorithm", "key");
        });
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void archiveReaderCanListButCannotMoveFolders() {
        service.change(7L, move);
        when(archive.canQuery(8L)).thenReturn(true);
        assertEquals(2, service.tree(8L).size());
        assertThrows(ServiceException.class, () -> service.change(8L,
                new Change("MOVE",2L,"QMS",1L,null,"还原","作废文件夹 / A","QMS",1,1,"test-pin")));
        verify(moveAccess).require(8L,"ARCHIVE","QMS");
    }

    @Test void moveAndReturnPreserveStatusAndHierarchy() {
        service.change(7L,move);
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_project_folder WHERE in_archive=1",Integer.class));
        assertEquals(2,db.queryForObject("SELECT parent_id FROM dcc_project_folder WHERE id=3",Integer.class));
        service.change(7L,new Change("MOVE",2L,"QMS",1L,null,"还原","作废文件夹 / A","QMS",1,1,"test-pin"));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dcc_project_folder WHERE in_archive=1",Integer.class));
        assertEquals("ACTIVE",db.queryForObject("SELECT status FROM dcc_controlled_file",String.class));
        verify(storage).restoreArchivePlacements(7L,10L,java.util.Set.of(2L,3L));
        verify(audit,times(2)).append(any());
    }
    @Test void cannotRestoreParentContainingRetiredRevision() {
        service.change(7L,move);
        db.update("UPDATE dcc_controlled_file SET status='OBSOLETE', superseded_by_file_id=91 WHERE id=90");
        assertThrows(ServiceException.class, () -> service.change(7L,
                new Change("MOVE",2L,"QMS",1L,null,"还原","作废文件夹 / A","QMS",1,1,"test-pin")));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_project_folder WHERE in_archive=1",Integer.class));
        verify(audit,times(1)).append(any());
    }
    @Test void rejectWrongActorRootCycleAndNonEmptyDelete() {
        assertThrows(ServiceException.class,()->service.change(8L,move));
        for (long target:new long[]{2,3}) {
            assertThrows(ServiceException.class,()->service.change(7L,new Change("MOVE",2L,"QMS",
                    target,null,"整理","QMS / A","通用",1,1,"test-pin")));
        }
        for (long id:new long[]{1,2,3}) assertThrows(ServiceException.class,()->service.change(7L,
                new Change("DELETE",id,"QMS",null,null,"删除","QMS","",0,0,"test-pin")));
        verifyNoInteractions(signatures,audit);
    }
    @Test void transferDirectly() { transfer(false); }
    @Test void restoreToOtherLibraryUpdatesLocationWithoutChangingState() { transfer(true); }
    private void transfer(boolean viaArchive) {
        db.execute("ALTER TABLE dcc_project_file_placement ADD id bigint DEFAULT 1");
        db.execute("ALTER TABLE dcc_controlled_file ADD master_id bigint DEFAULT 70");
        db.execute("ALTER TABLE dcc_controlled_file ADD dcc_project_code_id bigint DEFAULT 10");
        db.execute("CREATE TABLE dcc_controlled_file_master(id bigint,tenant_id bigint,dcc_project_code_id bigint)");
        db.execute("INSERT INTO dcc_controlled_file_master VALUES(70,1,10)");
        db.execute("CREATE TABLE dcc_controlled_file_name_claim(master_id bigint,tenant_id bigint,dcc_project_code_id bigint,deleted int)");
        db.execute("INSERT INTO dcc_controlled_file_name_claim VALUES(70,1,10,0)");
        db.execute("CREATE TABLE dcc_project_folder_storage_mapping(tenant_id bigint,project_folder_id bigint,project_code_id bigint,deleted int)");
        db.execute("INSERT INTO dcc_project_folder_storage_mapping VALUES(1,3,10,0)");
        if (viaArchive) service.change(7L,move);
        service.change(7L,new Change("MOVE",2L,"GENERAL",4L,null,"还原",viaArchive ? "作废文件夹 / A" : "QMS / A","通用",1,1,"test-pin"));
        for (var table:java.util.List.of("dcc_controlled_file_master","dcc_controlled_file_name_claim","dcc_controlled_file"))
            assertEquals(20,db.queryForObject("SELECT dcc_project_code_id FROM "+table,Integer.class));
        assertEquals(20,db.queryForObject("SELECT project_code_id FROM dcc_project_folder_storage_mapping",Integer.class));
        assertEquals(20,db.queryForObject("SELECT project_code_id FROM dcc_project_file_placement",Integer.class));
        assertEquals("ACTIVE",db.queryForObject("SELECT status FROM dcc_controlled_file",String.class));
    }
    @Test void onlySignedEmptyDeletionSucceeds() {
        assertThrows(ServiceException.class,()->service.change(7L,new Change("DELETE",5L,"QMS",null,null,"删除","QMS / 空","",0,0,"wrong")));
        assertEquals(0,db.queryForObject("SELECT deleted FROM dcc_project_folder WHERE id=5",Integer.class));
        service.change(7L,new Change("DELETE",5L,"QMS",null,null,"删除","QMS / 空","",0,0,"test-pin"));
        assertEquals(1,db.queryForObject("SELECT deleted FROM dcc_project_folder WHERE id=5",Integer.class));
        verify(audit).append(any());
    }
}
